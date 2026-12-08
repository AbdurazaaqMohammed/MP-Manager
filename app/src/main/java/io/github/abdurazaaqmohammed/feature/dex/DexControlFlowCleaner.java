package io.github.abdurazaaqmohammed.feature.dex;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Smali control-flow de-obfuscation pass and multi-DEX global search with automatic
 * class-descriptor deduplication.
 */
public final class DexControlFlowCleaner {

    private static final Pattern GOTO_LINE_PATTERN =
            Pattern.compile("^goto(?:/16|/32)?\\s+(:[A-Za-z0-9_$-]+)\\s*$");
    private static final Pattern LABEL_LINE_PATTERN =
            Pattern.compile("^(:[A-Za-z0-9_$-]+)\\s*$");

    public static final class SearchHit {
        @NonNull public final String dexName;
        @NonNull public final String classDescriptor;
        @NonNull public final String matchDetail;

        public SearchHit(@NonNull String dexName,
                         @NonNull String classDescriptor,
                         @NonNull String matchDetail) {
            this.dexName = dexName;
            this.classDescriptor = classDescriptor;
            this.matchDetail = matchDetail;
        }
    }

    private DexControlFlowCleaner() {
    }

    /**
     * Performs control-flow cleanup on Smali method bodies:
     * <ol>
     *   <li>Removes redundant {@code nop} instructions outside data blocks;</li>
     *   <li>Collapses chained unconditional {@code goto} trampolines;</li>
     *   <li>Removes fallthrough {@code goto :L} immediately preceding {@code :L};</li>
     *   <li>Strips unreachable dead instructions after unconditional {@code return}/{@code throw}/{@code goto}
     *       until the next label, {@code .catch}, or {@code .end method}.</li>
     * </ol>
     */
    @NonNull
    public static String cleanSmaliControlFlow(@Nullable String smali) {
        if (smali == null || smali.isEmpty()) return "";
        String[] rawLines = smali.replace("\r\n", "\n").split("\n", -1);
        List<String> out = new ArrayList<>(rawLines.length);

        boolean inMethod = false;
        boolean inDataDirective = false;
        List<String> methodLines = new ArrayList<>();

        for (String line : rawLines) {
            String trimmed = line.trim();
            if (!inMethod) {
                out.add(line);
                if (trimmed.startsWith(".method ")) {
                    inMethod = true;
                    inDataDirective = false;
                    methodLines.clear();
                }
            } else if (trimmed.equals(".end method")) {
                out.addAll(cleanMethodBody(methodLines));
                out.add(line);
                inMethod = false;
            } else {
                if (trimmed.startsWith(".packed-switch")
                        || trimmed.startsWith(".sparse-switch")
                        || trimmed.startsWith(".array-data")) {
                    inDataDirective = true;
                } else if (trimmed.startsWith(".end packed-switch")
                        || trimmed.startsWith(".end sparse-switch")
                        || trimmed.startsWith(".end array-data")) {
                    inDataDirective = false;
                }
                if (!inDataDirective && "nop".equals(trimmed)) {
                    continue;
                }
                methodLines.add(line);
            }
        }
        if (inMethod) {
            out.addAll(methodLines);
        }
        return String.join("\n", out);
    }

    @NonNull
    private static List<String> cleanMethodBody(@NonNull List<String> body) {
        Map<String, String> trampolineTargets = new LinkedHashMap<>();
        for (int i = 0; i < body.size() - 1; i++) {
            Matcher lm = LABEL_LINE_PATTERN.matcher(body.get(i).trim());
            if (lm.matches()) {
                String label = lm.group(1);
                for (int j = i + 1; j < body.size(); j++) {
                    String next = body.get(j).trim();
                    if (next.isEmpty() || next.startsWith("#")) continue;
                    Matcher gm = GOTO_LINE_PATTERN.matcher(next);
                    if (gm.matches() && !label.equals(gm.group(1))) {
                        trampolineTargets.put(label, gm.group(1));
                    }
                    break;
                }
            }
        }

        // Resolve multi-hop goto chains safely with cycle guard
        List<String> rewritten = new ArrayList<>(body.size());
        for (String line : body) {
            String trimmed = line.trim();
            Matcher gm = GOTO_LINE_PATTERN.matcher(trimmed);
            if (gm.matches()) {
                String target = gm.group(1);
                Set<String> seen = new LinkedHashSet<>();
                while (trampolineTargets.containsKey(target) && seen.add(target)) {
                    target = trampolineTargets.get(target);
                }
                int indentEnd = line.indexOf(trimmed);
                String indent = indentEnd > 0 ? line.substring(0, indentEnd) : "";
                rewritten.add(indent + "goto " + target);
            } else {
                rewritten.add(line);
            }
        }

        // Remove fallthrough gotos and unreachable instructions after unconditional transfers
        List<String> result = new ArrayList<>(rewritten.size());
        boolean unreachable = false;
        for (int i = 0; i < rewritten.size(); i++) {
            String line = rewritten.get(i);
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                result.add(line);
                continue;
            }
            if (LABEL_LINE_PATTERN.matcher(trimmed).matches()
                    || trimmed.startsWith(".catch")
                    || trimmed.startsWith(".end ")
                    || trimmed.startsWith(".packed-switch")
                    || trimmed.startsWith(".sparse-switch")
                    || trimmed.startsWith(".array-data")) {
                unreachable = false;
                result.add(line);
                continue;
            }
            if (unreachable && !trimmed.startsWith(".")) {
                continue;
            }

            Matcher gm = GOTO_LINE_PATTERN.matcher(trimmed);
            if (gm.matches()) {
                String nextLabel = findNextLabel(rewritten, i + 1);
                if (gm.group(1).equals(nextLabel)) {
                    unreachable = false;
                    continue;
                }
                result.add(line);
                unreachable = true;
                continue;
            }

            result.add(line);
            if (isUnconditionalTransfer(trimmed)) {
                unreachable = true;
            }
        }
        return result;
    }

    @Nullable
    private static String findNextLabel(@NonNull List<String> lines, int startIdx) {
        for (int i = startIdx; i < lines.size(); i++) {
            String t = lines.get(i).trim();
            if (t.isEmpty() || t.startsWith("#")) continue;
            Matcher m = LABEL_LINE_PATTERN.matcher(t);
            return m.matches() ? m.group(1) : null;
        }
        return null;
    }

    private static boolean isUnconditionalTransfer(@NonNull String trimmed) {
        return trimmed.equals("return-void")
                || trimmed.startsWith("return ")
                || trimmed.startsWith("return-wide ")
                || trimmed.startsWith("return-object ")
                || trimmed.startsWith("throw ");
    }

    /**
     * Searches across multiple DEX files and automatically deduplicates matching class descriptors,
     * preserving the first DEX file in which each matching class appears.
     */
    @NonNull
    public static List<SearchHit> searchMultiDexDeduplicated(@NonNull List<File> dexFiles,
                                                             @NonNull String query) throws IOException {
        List<SearchHit> hits = new ArrayList<>();
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return hits;

        Set<String> seenClasses = new LinkedHashSet<>();
        for (File dexFile : dexFiles) {
            if (dexFile == null || !dexFile.isFile()) continue;
            DexBackedDexFile dex = DexFileFactory.loadDexFile(dexFile, null);
            for (ClassDef def : dex.getClasses()) {
                String type = def.getType();
                if (seenClasses.contains(type)) continue;
                String match = findMatchInClass(def, q);
                if (match != null) {
                    seenClasses.add(type);
                    hits.add(new SearchHit(dexFile.getName(), type, match));
                }
            }
        }
        return hits;
    }

    @Nullable
    private static String findMatchInClass(@NonNull ClassDef def, @NonNull String lowerQuery) {
        if (def.getType().toLowerCase(Locale.ROOT).contains(lowerQuery)) {
            return "class " + def.getType();
        }
        for (Method m : def.getMethods()) {
            if (m.getName().toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                return "method " + m.getName();
            }
            MethodImplementation impl = m.getImplementation();
            if (impl != null) {
                for (Instruction insn : impl.getInstructions()) {
                    if (insn instanceof ReferenceInstruction ref) {
                        String refStr = String.valueOf(ref.getReference());
                        if (refStr.toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                            return m.getName() + ": " + refStr;
                        }
                    }
                }
            }
        }
        return null;
    }
}
