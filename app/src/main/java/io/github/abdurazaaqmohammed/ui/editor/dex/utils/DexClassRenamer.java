package io.github.abdurazaaqmohammed.ui.editor.dex.utils;

import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.AnnotationElement;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.ExceptionHandler;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.TryBlock;
import com.android.tools.smali.dexlib2.iface.debug.DebugItem;
import com.android.tools.smali.dexlib2.iface.debug.StartLocal;
import com.android.tools.smali.dexlib2.iface.instruction.DualReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.CallSiteReference;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodHandleReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodProtoReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.iface.reference.TypeReference;
import com.android.tools.smali.dexlib2.iface.value.AnnotationEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.ArrayEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EnumEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.FieldEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodHandleEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodTypeEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.TypeEncodedValue;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java engine for MT-Manager-style class and package renaming in Smali / DEX trees.
 * Handles input validation, DEX/ClassDef prefiltering, Dalvik descriptor rewriting,
 * generic signature rewriting, and optional common class-name string updates.
 */
public final class DexClassRenamer {

    public enum ValidationError {
        NONE,
        EMPTY,
        INVALID_NAME,
        SAME_NAME,
        NO_CLASSES_IN_PACKAGE,
        TARGET_EXISTS
    }

    public record ValidationResult(ValidationError error, String normalizedTarget, String conflictClass) {}

    public record RewriteResult(String text, int replacements) {}

    public static final class RenameContext {
        public final Map<String, String> renameMap;
        public final Map<String, String> dotMap;
        public final Set<String> targetDescriptors;
        public final boolean modifyCommonStrings;

        private RenameContext(Map<String, String> renameMap,
                              Map<String, String> dotMap,
                              Set<String> targetDescriptors,
                              boolean modifyCommonStrings) {
            this.renameMap = renameMap;
            this.dotMap = dotMap;
            this.targetDescriptors = targetDescriptors;
            this.modifyCommonStrings = modifyCommonStrings;
        }
    }

    private DexClassRenamer() {}

    /** Trims input, converts dots to slashes, and strips surrounding slashes. */
    public static String normalizeSlashName(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replace('.', '/');
        int start = 0;
        int end = s.length();
        while (start < end && s.charAt(start) == '/') start++;
        while (end > start && s.charAt(end - 1) == '/') end--;
        return s.substring(start, end);
    }

    /** Returns true when {@code slashName} is syntactically valid for a Dalvik class or package path. */
    public static boolean isValidSlashName(String slashName) {
        if (slashName == null || slashName.isEmpty()) return false;
        if (slashName.charAt(0) == '/' || slashName.charAt(slashName.length() - 1) == '/') return false;
        boolean lastWasSlash = false;
        for (int i = 0; i < slashName.length(); i++) {
            char c = slashName.charAt(i);
            if (c == '/') {
                if (lastWasSlash) return false;
                lastWasSlash = true;
                continue;
            }
            lastWasSlash = false;
            if (!isDescriptorNameChar(c)) return false;
        }
        return true;
    }

    private static boolean isDescriptorNameChar(char c) {
        if (Character.isWhitespace(c) || c < 0x20 || c == 0x7f) return false;
        return switch (c) {
            case ';', '[', '(', ')', ':', '"', '\'', '\\', '#', '{', '}', ',', '<', '>' -> false;
            default -> true;
        };
    }

    public static ValidationResult validate(String oldSlash, String rawNewInput, boolean isPackage, Set<String> allClassNames) {
        String oldNorm = normalizeSlashName(oldSlash);
        String newNorm = normalizeSlashName(rawNewInput);
        if (newNorm.isEmpty()) {
            return new ValidationResult(ValidationError.EMPTY, newNorm, null);
        }
        if (!isValidSlashName(newNorm)) {
            return new ValidationResult(ValidationError.INVALID_NAME, newNorm, null);
        }
        if (oldNorm.equals(newNorm)) {
            return new ValidationResult(ValidationError.SAME_NAME, newNorm, null);
        }
        Map<String, String> renameMap = buildRenameMap(oldNorm, newNorm, isPackage, allClassNames);
        if (renameMap.isEmpty()) {
            return new ValidationResult(ValidationError.NO_CLASSES_IN_PACKAGE, newNorm, null);
        }
        Set<String> seenTargets = new HashSet<>(renameMap.size() * 2);
        for (String target : renameMap.values()) {
            if (!seenTargets.add(target)) {
                return new ValidationResult(ValidationError.TARGET_EXISTS, newNorm, target);
            }
            if (allClassNames != null && allClassNames.contains(target) && !renameMap.containsKey(target)) {
                return new ValidationResult(ValidationError.TARGET_EXISTS, newNorm, target);
            }
        }
        return new ValidationResult(ValidationError.NONE, newNorm, null);
    }

    public static LinkedHashMap<String, String> buildRenameMap(String oldSlash,
                                                             String newSlash,
                                                             boolean isPackage,
                                                             Collection<String> allClassNames) {
        LinkedHashMap<String, String> map = new LinkedHashMap<>();
        String oldNorm = normalizeSlashName(oldSlash);
        String newNorm = normalizeSlashName(newSlash);
        if (allClassNames == null || oldNorm.isEmpty() || newNorm.isEmpty() || oldNorm.equals(newNorm)) {
            return map;
        }
        if (!isPackage) {
            if (allClassNames.contains(oldNorm)) {
                map.put(oldNorm, newNorm);
            }
            return map;
        }
        String prefix = oldNorm + "/";
        for (String cls : allClassNames) {
            if (cls != null && cls.startsWith(prefix)) {
                map.put(cls, newNorm + cls.substring(oldNorm.length()));
            }
        }
        return map;
    }

    public static RenameContext prepare(Map<String, String> renameMap, boolean modifyCommonStrings) {
        Map<String, String> safeMap = renameMap != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(renameMap))
                : Collections.emptyMap();
        Set<String> descriptors = new HashSet<>(safeMap.size() * 2);
        Map<String, String> dots = new HashMap<>(safeMap.size() * 2);
        for (Map.Entry<String, String> e : safeMap.entrySet()) {
            descriptors.add("L" + e.getKey() + ";");
            dots.put(e.getKey().replace('/', '.'), e.getValue().replace('/', '.'));
        }
        return new RenameContext(safeMap, Collections.unmodifiableMap(dots),
                Collections.unmodifiableSet(descriptors), modifyCommonStrings);
    }

    /** Matches exact class-name literal forms: dot, slash, descriptor, and array descriptors. */
    public static String matchCommonClassString(String decoded, RenameContext ctx) {
        if (decoded == null || decoded.isEmpty() || ctx == null || !ctx.modifyCommonStrings) {
            return null;
        }
        int len = decoded.length();
        int arrays = 0;
        while (arrays < len && decoded.charAt(arrays) == '[') {
            arrays++;
        }
        String body = arrays > 0 ? decoded.substring(arrays) : decoded;
        if (arrays == 0) {
            String mapped = ctx.renameMap.get(body);
            if (mapped != null) return mapped;
            mapped = ctx.dotMap.get(body);
            if (mapped != null) return mapped;
            if (body.length() > 2 && body.charAt(0) == 'L' && body.charAt(body.length() - 1) == ';') {
                String inner = body.substring(1, body.length() - 1);
                mapped = ctx.renameMap.get(inner);
                if (mapped != null) return "L" + mapped + ";";
            }
            return null;
        }
        if (body.length() > 2 && body.charAt(0) == 'L' && body.charAt(body.length() - 1) == ';') {
            String inner = body.substring(1, body.length() - 1);
            String mapped = ctx.renameMap.get(inner);
            if (mapped != null) {
                return repeatBracket(arrays) + "L" + mapped + ";";
            }
            mapped = ctx.dotMap.get(inner);
            if (mapped != null) {
                return repeatBracket(arrays) + "L" + mapped + ";";
            }
        }
        return null;
    }

    private static String repeatBracket(int count) {
        if (count == 1) return "[";
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append('[');
        return sb.toString();
    }

    /** Fast O(N_dex) precheck over a DEX file's type and string pools before scanning classes. */
    public static boolean dexMayReference(DexBackedDexFile dexFile, RenameContext ctx) {
        if (dexFile == null || ctx == null || ctx.renameMap.isEmpty()) return false;
        for (TypeReference typeRef : dexFile.getTypeReferences()) {
            if (isTargetType(typeRef.getType(), ctx)) return true;
        }
        for (StringReference strRef : dexFile.getStringReferences()) {
            String s = strRef.getString();
            if (ctx.modifyCommonStrings && matchCommonClassString(s, ctx) != null) {
                return true;
            }
            if (s.indexOf('L') >= 0 && containsGenericSignatureTarget(s, ctx)) {
                return true;
            }
        }
        return false;
    }

    /** Fast AST/reference precheck to avoid Baksmali disassembly for unrelated classes. */
    public static boolean classMayReference(ClassDef def, RenameContext ctx) {
        if (def == null || ctx == null || ctx.renameMap.isEmpty()) return false;
        if (isTargetType(def.getType(), ctx)) return true;
        if (isTargetType(def.getSuperclass(), ctx)) return true;
        for (String iface : def.getInterfaces()) {
            if (isTargetType(iface, ctx)) return true;
        }
        for (Annotation ann : def.getAnnotations()) {
            if (annotationMayReference(ann, ctx)) return true;
        }
        for (Field field : def.getFields()) {
            if (isTargetType(field.getType(), ctx)) return true;
            for (Annotation ann : field.getAnnotations()) {
                if (annotationMayReference(ann, ctx)) return true;
            }
            if (encodedValueMayReference(field.getInitialValue(), ctx, false)) return true;
        }
        for (Method method : def.getMethods()) {
            if (isTargetType(method.getReturnType(), ctx)) return true;
            for (CharSequence paramType : method.getParameterTypes()) {
                if (isTargetType(paramType.toString(), ctx)) return true;
            }
            for (Annotation ann : method.getAnnotations()) {
                if (annotationMayReference(ann, ctx)) return true;
            }
            for (MethodParameter param : method.getParameters()) {
                for (Annotation ann : param.getAnnotations()) {
                    if (annotationMayReference(ann, ctx)) return true;
                }
            }
            MethodImplementation impl = method.getImplementation();
            if (impl != null) {
                for (TryBlock<? extends ExceptionHandler> tb : impl.getTryBlocks()) {
                    for (ExceptionHandler eh : tb.getExceptionHandlers()) {
                        if (isTargetType(eh.getExceptionType(), ctx)) return true;
                    }
                }
                for (DebugItem dbg : impl.getDebugItems()) {
                    if (dbg instanceof StartLocal local) {
                        if (isTargetType(local.getType(), ctx)) return true;
                        String sig = local.getSignature();
                        if (sig != null && containsGenericSignatureTarget(sig, ctx)) return true;
                    }
                }
                for (Instruction insn : impl.getInstructions()) {
                    if (insn instanceof ReferenceInstruction refInsn) {
                        if (referenceMayReference(refInsn.getReference(), ctx)) return true;
                    }
                    if (insn instanceof DualReferenceInstruction dual) {
                        if (referenceMayReference(dual.getReference2(), ctx)) return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean annotationMayReference(Annotation ann, RenameContext ctx) {
        if (ann == null) return false;
        String annType = ann.getType();
        if (isTargetType(annType, ctx)) return true;
        boolean isSig = "Ldalvik/annotation/Signature;".equals(annType);
        for (AnnotationElement el : ann.getElements()) {
            if (encodedValueMayReference(el.getValue(), ctx, isSig)) return true;
        }
        return false;
    }

    private static boolean encodedValueMayReference(EncodedValue val, RenameContext ctx, boolean insideSignatureAnnotation) {
        if (val == null) return false;
        if (val instanceof TypeEncodedValue tv) {
            return isTargetType(tv.getValue(), ctx);
        } else if (val instanceof StringEncodedValue sv) {
            String s = sv.getValue();
            if (insideSignatureAnnotation && containsGenericSignatureTarget(s, ctx)) return true;
            return ctx.modifyCommonStrings && matchCommonClassString(s, ctx) != null;
        } else if (val instanceof FieldEncodedValue fv) {
            return referenceMayReference(fv.getValue(), ctx);
        } else if (val instanceof EnumEncodedValue ev) {
            return referenceMayReference(ev.getValue(), ctx);
        } else if (val instanceof MethodEncodedValue mv) {
            return referenceMayReference(mv.getValue(), ctx);
        } else if (val instanceof MethodTypeEncodedValue mtv) {
            return referenceMayReference(mtv.getValue(), ctx);
        } else if (val instanceof MethodHandleEncodedValue mhv) {
            return referenceMayReference(mhv.getValue(), ctx);
        } else if (val instanceof AnnotationEncodedValue av) {
            if (isTargetType(av.getType(), ctx)) return true;
            boolean nestedSig = insideSignatureAnnotation || "Ldalvik/annotation/Signature;".equals(av.getType());
            for (AnnotationElement el : av.getElements()) {
                if (encodedValueMayReference(el.getValue(), ctx, nestedSig)) return true;
            }
        } else if (val instanceof ArrayEncodedValue arr) {
            for (EncodedValue sub : arr.getValue()) {
                if (encodedValueMayReference(sub, ctx, insideSignatureAnnotation)) return true;
            }
        }
        return false;
    }

    private static boolean referenceMayReference(Reference ref, RenameContext ctx) {
        if (ref == null) return false;
        if (ref instanceof TypeReference tr) {
            return isTargetType(tr.getType(), ctx);
        } else if (ref instanceof FieldReference fr) {
            return isTargetType(fr.getDefiningClass(), ctx) || isTargetType(fr.getType(), ctx);
        } else if (ref instanceof MethodReference mr) {
            if (isTargetType(mr.getDefiningClass(), ctx) || isTargetType(mr.getReturnType(), ctx)) return true;
            for (CharSequence p : mr.getParameterTypes()) {
                if (isTargetType(p.toString(), ctx)) return true;
            }
            return false;
        } else if (ref instanceof MethodProtoReference pr) {
            if (isTargetType(pr.getReturnType(), ctx)) return true;
            for (CharSequence p : pr.getParameterTypes()) {
                if (isTargetType(p.toString(), ctx)) return true;
            }
            return false;
        } else if (ref instanceof StringReference sr) {
            return ctx.modifyCommonStrings && matchCommonClassString(sr.getString(), ctx) != null;
        } else if (ref instanceof MethodHandleReference mhr) {
            return referenceMayReference(mhr.getMemberReference(), ctx);
        } else if (ref instanceof CallSiteReference csr) {
            if (referenceMayReference(csr.getMethodHandle(), ctx)) return true;
            if (referenceMayReference(csr.getMethodProto(), ctx)) return true;
            for (EncodedValue extra : csr.getExtraArguments()) {
                if (encodedValueMayReference(extra, ctx, false)) return true;
            }
            return false;
        }
        return false;
    }

    private static boolean isTargetType(String type, RenameContext ctx) {
        if (type == null || type.isEmpty()) return false;
        int start = 0;
        while (start < type.length() && type.charAt(start) == '[') start++;
        String base = start == 0 ? type : type.substring(start);
        return ctx.targetDescriptors.contains(base);
    }

    public static RewriteResult rewriteSmali(String smali, Map<String, String> renameMap, boolean modifyCommonStrings) {
        return rewriteSmali(smali, prepare(renameMap, modifyCommonStrings));
    }

    /** Rewrites Dalvik descriptors, generic signatures, and optional common class-name strings in Smali text. */
    public static RewriteResult rewriteSmali(String smali, RenameContext ctx) {
        if (smali == null || smali.isEmpty() || ctx == null || ctx.renameMap.isEmpty()) {
            return new RewriteResult(smali, 0);
        }
        final StringBuilder[] outHolder = new StringBuilder[1];
        final int[] copiedPos = new int[1];
        int totalReplacements = 0;
        int annotationDepth = 0;
        int sigDepth = 0;
        int len = smali.length();
        int lineStart = 0;

        while (lineStart < len) {
            int lineEnd = smali.indexOf('\n', lineStart);
            int contentEnd;
            int nextLineStart;
            if (lineEnd < 0) {
                contentEnd = len;
                nextLineStart = len;
            } else {
                contentEnd = lineEnd;
                nextLineStart = lineEnd + 1;
            }
            int trimmedLenEnd = contentEnd;
            if (trimmedLenEnd > lineStart && smali.charAt(trimmedLenEnd - 1) == '\r') {
                trimmedLenEnd--;
            }

            String line = smali.substring(lineStart, contentEnd);
            String trimmed = smali.substring(lineStart, trimmedLenEnd).trim();

            if (tokenAt(trimmed, 0, ".annotation") || tokenAt(trimmed, 0, ".subannotation")
                    || (annotationDepth > 0 && subannotationValue(trimmed))) {
                annotationDepth++;
                int commentPos = trimmed.indexOf('#');
                String nonComment = commentPos >= 0 ? trimmed.substring(0, commentPos) : trimmed;
                if (sigDepth > 0 || nonComment.contains("Ldalvik/annotation/Signature;")) {
                    sigDepth++;
                }
            }

            boolean isLocalDirective = tokenAt(trimmed, 0, ".local");
            boolean isRuntimeStringLine = annotationDepth > 0
                    || tokenAt(trimmed, 0, "const-string")
                    || tokenAt(trimmed, 0, "const-string/jumbo")
                    || tokenAt(trimmed, 0, ".field");

            totalReplacements += rewriteLineInto(
                    line, ctx, sigDepth > 0, isLocalDirective, isRuntimeStringLine,
                    smali, lineStart, outHolder, copiedPos);

            if (endDirective(trimmed, "annotation") || endDirective(trimmed, "subannotation")) {
                if (sigDepth > 0) sigDepth--;
                if (annotationDepth > 0) annotationDepth--;
            }

            lineStart = nextLineStart;
        }
        if (totalReplacements == 0 || outHolder[0] == null) {
            return new RewriteResult(smali, 0);
        }
        outHolder[0].append(smali, copiedPos[0], len);
        return new RewriteResult(outHolder[0].toString(), totalReplacements);
    }

    /** Rewrites one Smali source line, appending into {@code out} lazily if anything changes. */
    private static int rewriteLineInto(String line,
                                       RenameContext ctx,
                                       boolean inSignatureAnnotation,
                                       boolean isLocalDirective,
                                       boolean isRuntimeStringLine,
                                       String fullSmali,
                                       int lineAbsStart,
                                       StringBuilder[] outHolder,
                                       int[] copiedPos) {
        int replacements = 0;
        int len = line.length();
        boolean sawColon = false;
        int i = 0;

        while (i < len) {
            char c = line.charAt(i);
            if (c == '#') {
                break; // Comment runs to end of line
            }
            if (c == ':') {
                sawColon = true;
            }
            if (c == '"') {
                int close = findClosingQuote(line, i);
                if (close < 0) break;
                String rawLiteral = line.substring(i + 1, close);
                String decoded = SmaliSearchText.unescape(rawLiteral);
                String replaced = null;
                int delta = 0;

                if (inSignatureAnnotation || (isLocalDirective && sawColon)) {
                    RewriteResult sigRes = rewriteGenericSignature(decoded, ctx);
                    if (sigRes.replacements() > 0) {
                        replaced = sigRes.text();
                        delta = sigRes.replacements();
                    }
                } else if (isRuntimeStringLine && ctx.modifyCommonStrings) {
                    String commonRep = matchCommonClassString(decoded, ctx);
                    if (commonRep != null && !commonRep.equals(decoded)) {
                        replaced = commonRep;
                        delta = 1;
                    }
                }

                if (delta > 0 && replaced != null) {
                    StringBuilder out = ensureOut(outHolder, fullSmali, copiedPos, lineAbsStart + i + 1);
                    out.append(SmaliSearchText.escape(replaced));
                    copiedPos[0] = lineAbsStart + close;
                    replacements += delta;
                }
                i = close + 1;
                continue;
            }

            if (c == '(') {
                i++;
                while (i < len) {
                    char pc = line.charAt(i);
                    if (pc == ')') {
                        i++;
                        while (i < len && line.charAt(i) == '[') i++;
                        if (i < len && line.charAt(i) == 'L') {
                            int semi = scanDescriptorEnd(line, i);
                            if (semi > i) {
                                String inner = line.substring(i + 1, semi);
                                String mapped = ctx.renameMap.get(inner);
                                if (mapped != null) {
                                    StringBuilder out = ensureOut(outHolder, fullSmali, copiedPos, lineAbsStart + i + 1);
                                    out.append(mapped);
                                    copiedPos[0] = lineAbsStart + semi;
                                    replacements++;
                                }
                                i = semi + 1;
                            }
                        }
                        break;
                    } else if (pc == '[' || isPrimitiveDescriptor(pc)) {
                        i++;
                    } else if (pc == 'L') {
                        int semi = scanDescriptorEnd(line, i);
                        if (semi > i) {
                            String inner = line.substring(i + 1, semi);
                            String mapped = ctx.renameMap.get(inner);
                            if (mapped != null) {
                                StringBuilder out = ensureOut(outHolder, fullSmali, copiedPos, lineAbsStart + i + 1);
                                out.append(mapped);
                                copiedPos[0] = lineAbsStart + semi;
                                replacements++;
                            }
                            i = semi + 1;
                        } else {
                            break;
                        }
                    } else {
                        break;
                    }
                }
                continue;
            }

            if (c == 'L' && canStartDescriptor(line, i)) {
                int semi = scanDescriptorEnd(line, i);
                if (semi > i) {
                    String inner = line.substring(i + 1, semi);
                    String mapped = ctx.renameMap.get(inner);
                    if (mapped != null) {
                        StringBuilder out = ensureOut(outHolder, fullSmali, copiedPos, lineAbsStart + i + 1);
                        out.append(mapped);
                        copiedPos[0] = lineAbsStart + semi;
                        replacements++;
                    }
                    i = semi + 1;
                    continue;
                }
            }
            i++;
        }
        return replacements;
    }

    private static StringBuilder ensureOut(StringBuilder[] outHolder, String src, int[] copiedPos, int upTo) {
        if (outHolder[0] == null) {
            outHolder[0] = new StringBuilder(src.length() + 64);
        }
        outHolder[0].append(src, copiedPos[0], upTo);
        return outHolder[0];
    }

    private static int findClosingQuote(String line, int openQuotePos) {
        boolean escaped = false;
        for (int i = openQuotePos + 1; i < line.length(); i++) {
            char c = line.charAt(i);
            if (escaped) {
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                return i;
            }
        }
        return -1;
    }

    private static boolean canStartDescriptor(String line, int pos) {
        if (pos == 0) return true;
        char prev = line.charAt(pos - 1);
        return switch (prev) {
            case ' ', '\t', '[', ':', ',', '=', '{', ')', ';', '@' -> true;
            default -> false;
        };
    }

    private static boolean isPrimitiveDescriptor(char c) {
        return c == 'Z' || c == 'B' || c == 'S' || c == 'C'
                || c == 'I' || c == 'J' || c == 'F' || c == 'D' || c == 'V';
    }

    private static int scanDescriptorEnd(String line, int lPos) {
        int len = line.length();
        for (int i = lPos + 1; i < len; i++) {
            char c = line.charAt(i);
            if (c == ';') {
                return i > lPos + 1 ? i : -1;
            }
            if (c != '/' && !isDescriptorNameChar(c)) {
                return -1;
            }
        }
        return -1;
    }

    private static boolean containsGenericSignatureTarget(String s, RenameContext ctx) {
        if (s == null || s.indexOf('L') < 0) return false;
        return scanGenericSignature(s, ctx, null) > 0;
    }

    public static RewriteResult rewriteGenericSignature(String s, RenameContext ctx) {
        if (s == null || s.isEmpty() || ctx == null || ctx.renameMap.isEmpty() || s.indexOf('L') < 0) {
            return new RewriteResult(s, 0);
        }
        StringBuilder out = new StringBuilder(s.length());
        int count = scanGenericSignature(s, ctx, out);
        return count > 0 ? new RewriteResult(out.toString(), count) : new RewriteResult(s, 0);
    }

    /**
     * Parses Dalvik generic signature fragments (class opens, descriptors, method signatures, and
     * type-parameter bounds). Passes over tokens when {@code out == null}; writes rewritten text when {@code out != null}.
     */
    private static int scanGenericSignature(String s, RenameContext ctx, StringBuilder out) {
        int len = s.length();
        int count = 0;
        int copied = 0;
        boolean inParamList = false;
        int i = 0;

        while (i < len) {
            char c = s.charAt(i);
            if (c == '(') {
                inParamList = true;
                i++;
                continue;
            }
            if (c == ')') {
                inParamList = false;
                i++;
                continue;
            }
            if (c == 'T' && (inParamList || canStartSignatureType(s, i))) {
                int tvEnd = scanTypeVarEnd(s, i);
                if (tvEnd > i) {
                    i = tvEnd + 1;
                    continue;
                }
            }
            if (c == 'L' && (inParamList || canStartSignatureType(s, i))) {
                int end = scanSignatureTypeEnd(s, i);
                if (end > i + 1) {
                    String inner = s.substring(i + 1, end);
                    String mapped = ctx.renameMap.get(inner);
                    if (mapped != null) {
                        count++;
                        if (out == null) return count;
                        out.append(s, copied, i + 1);
                        out.append(mapped);
                        copied = end;
                    }
                    // Jump past the class name so hyphens inside its package cannot trigger a false boundary.
                    i = end;
                    continue;
                }
            }
            i++;
        }
        if (out != null && count > 0) {
            out.append(s, copied, len);
        }
        return count;
    }

    private static boolean canStartSignatureType(String s, int pos) {
        if (pos == 0) return true;
        char prev = s.charAt(pos - 1);
        return switch (prev) {
            case ';', '[', '(', ')', '<', '>', ':', '+', '-', '*', ',', '^' -> true;
            default -> false;
        };
    }

    private static int scanTypeVarEnd(String s, int tPos) {
        int len = s.length();
        for (int i = tPos + 1; i < len; i++) {
            char c = s.charAt(i);
            if (c == ';') {
                return i > tPos + 1 ? i : -1;
            }
            if (c == ':' || c == '/' || c == '<' || c == '>' || c == '(' || c == ')') {
                return -1;
            }
        }
        return -1;
    }

    private static int scanSignatureTypeEnd(String s, int lPos) {
        int len = s.length();
        for (int i = lPos + 1; i < len; i++) {
            char c = s.charAt(i);
            if (c == ';' || c == '<' || c == '.') {
                return i;
            }
            if (c != '/' && !isDescriptorNameChar(c)) {
                return -1;
            }
        }
        return len;
    }

    private static boolean tokenAt(String text, int start, String token) {
        int end = start + token.length();
        return text.startsWith(token, start) && (end == text.length()
                || Character.isWhitespace(text.charAt(end)) || text.charAt(end) == '#');
    }

    private static int skipWhitespace(String text, int start) {
        while (start < text.length() && Character.isWhitespace(text.charAt(start))) start++;
        return start;
    }

    private static boolean endDirective(String text, String kind) {
        return tokenAt(text, 0, ".end") && tokenAt(text, skipWhitespace(text, 4), kind);
    }

    private static boolean subannotationValue(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '#' || c == '"' || c == '\'') return false;
            if (c == '=') return tokenAt(text, skipWhitespace(text, i + 1), ".subannotation");
        }
        return false;
    }
}
