package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.AnnotationElement;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.iface.value.AnnotationEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.ArrayEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EncodedValue;
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliIndentFormatter;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.RegexGuard;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Matching, dex-pool scan, smali generation and snippet-highlight ops for {@link SearchTask}.
 * Extracted from SearchTask. W-13 SF P3.
 */
final class SearchTaskOps {

    private SearchTaskOps() {
    }

    private static final Set<String> SMALI_KEYWORDS = new HashSet<>();

    static void initSmaliKeywords() {
        // Directives, registers, and opcode segments
        String[] words = {
            ".class", ".super", ".implements", ".source", ".field", ".method", ".end", ".registers", ".locals",
            ".array-data", ".packed-switch", ".sparse-switch", ".catch", ".catchall", ".line", ".local", ".prologue",
            ".epilogue", ".param", ".annotation", "move", "return", "const", "monitor", "check-cast", "instance-of",
            "array-length", "new-instance", "new-array", "filled-new-array", "fill-array-data", "throw", "goto",
            "cmpl", "cmpg", "cmp", "if", "aget", "aput", "sget", "sput", "iget", "iput", "invoke", "v0", "v1", "v2",
            "v3", "v4", "v5", "p0", "p1", "p2"
        };
        Collections.addAll(SMALI_KEYWORDS, words);
    }

    static boolean checkMatchInRange(SearchTask task, String text, int start, int end) {
        if (task.isRegex) return task.compiledPattern != null && RegexGuard.boundedMatcher(task.compiledPattern, text.subSequence(start, end)).find();
        boolean ignoreCase = !task.matchCase;
        int len = task.query.length();
        int lastStart = end - len;
        if (lastStart < start) return false; // range shorter than the task.query: no match possible
        if (task.exactlyMatch) return (lastStart == start) && text.regionMatches(ignoreCase, start, task.query, 0, len);
        if (!ignoreCase) {
            // Fast path: String.indexOf is intrinsified, regionMatches(ignoreCase) is not.
            int at = text.indexOf(task.query, start);
            return at >= 0 && at <= lastStart;
        }
        for (int i = start; i <= lastStart; i++)
            if (text.regionMatches(ignoreCase, i, task.query, 0, len)) return true;
        return false;
    }

    static boolean checkMatch(SearchTask task, String text) {
        if (task.isRegex) {
            if (task.compiledPattern == null) return false;
            try {
                return RegexGuard.boundedMatcher(task.compiledPattern, text).find();
            } catch (StackOverflowError | OutOfMemoryError e) {
                return false;
            }
        }
        if (task.matchCase) return task.exactlyMatch ? text.equals(task.query) : text.contains(task.query);
        return task.exactlyMatch ? text.equalsIgnoreCase(task.query) : containsIgnoreCase(text, task.query);
    }

    static boolean hasMatchingString(SearchTask task, ClassDef def) {
        if (matchingAnnotations(task, def.getAnnotations())) return true;
        for (Field field : def.getFields()) {
            if (matchingValue(task, field.getInitialValue()) || matchingAnnotations(task, field.getAnnotations())) return true;
        }
        for (Method method : def.getMethods()) {
            if (matchingAnnotations(task, method.getAnnotations())) return true;
            for (MethodParameter parameter : method.getParameters())
                if (matchingAnnotations(task, parameter.getAnnotations())) return true;
            MethodImplementation implementation = method.getImplementation();
            if (implementation == null) continue;
            for (Instruction instruction : implementation.getInstructions()) {
                if (instruction instanceof ReferenceInstruction reference
                        && reference.getReference() instanceof StringReference string
                        && checkMatch(task, string.getString())) return true;
            }
        }
        return false;
    }

    static boolean matchingAnnotations(SearchTask task, Set<? extends Annotation> annotations) {
        for (Annotation annotation : annotations)
            for (AnnotationElement element : annotation.getElements())
                if (matchingValue(task, element.getValue())) return true;
        return false;
    }

    static boolean matchingValue(SearchTask task, EncodedValue value) {
        if (value instanceof StringEncodedValue string) return checkMatch(task, string.getValue());
        if (value instanceof ArrayEncodedValue array) {
            for (EncodedValue child : array.getValue()) if (matchingValue(task, child)) return true;
        } else if (value instanceof AnnotationEncodedValue annotation) {
            for (AnnotationElement element : annotation.getElements())
                if (matchingValue(task, element.getValue())) return true;
        }
        return false;
    }

    static Map<DexBackedDexFile, Set<String>> buildDexMatchedStrings(SearchTask task, List<ClassDef> classes, int numThreads) {
        if (task.isStopped) return Collections.emptyMap();
        Set<DexBackedDexFile> uniqueDex = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (ClassDef cd : classes) {
            if (cd instanceof DexBackedClassDef) {
                uniqueDex.add(((DexBackedClassDef) cd).dexFile);
            }
        }
        if (uniqueDex.isEmpty() || task.isStopped) return Collections.emptyMap();

        Map<DexBackedDexFile, Set<String>> result = new ConcurrentHashMap<>();
        List<DexBackedDexFile> dexList = new ArrayList<>(uniqueDex);
        if (dexList.size() == 1) {
            DexBackedDexFile dex = dexList.get(0);
            result.put(dex, scanDexMatchedStrings(task, dex));
            return result;
        }
        ExecutorService pool = AppExecutors.fixedWorkerPool(Math.min(numThreads, dexList.size()));
        for (DexBackedDexFile dex : dexList) {
            pool.execute(() -> result.put(dex, scanDexMatchedStrings(task, dex)));
        }
        pool.shutdown();
        try {
            pool.awaitTermination(5, TimeUnit.MINUTES);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        return result;
    }

    static Set<String> scanDexMatchedStrings(SearchTask task, DexBackedDexFile dex) {
        if (task.isStopped || !DexPoolPrefilter.maybeInDexPool(dex, task.query, task.matchCase)) {
            return Collections.emptySet();
        }
        List<String> pool = dex.getStringSection();
        int poolSize = pool.size();
        Set<String> matched = new HashSet<>();
        for (int i = 0; i < poolSize; i++) {
            if ((i & 255) == 0 && task.isStopped) {
                return Collections.emptySet();
            }
            String s = pool.get(i);
            if (s != null && contains(s, task.query, task.matchCase)) {
                matched.add(s);
                if (matched.size() * 4 > poolSize) {
                    // Too common in this DEX; skip per-class reference scan and disassemble directly.
                    return DexPoolPrefilter.SKIP_REF_FILTER;
                }
            }
        }
        return matched.isEmpty() ? Collections.emptySet() : matched;
    }



    static String generateSmaliUnpooled(SearchTask task, ClassDef classDef, String rawSmali) {
        String body = SmaliIndentFormatter.format(rawSmali);
        String dexFileName = "unknown.dex";
        if (task.editorActivity.classTree != null) {
            dexFileName = task.editorActivity.classTree.findDexFileNameForClass(classDef);
        }
        return "# " + dexFileName + "\n\n" + body;
    }

    static boolean isCommonSmaliWord(String query) {
        if (query.contains(" ") || query.contains(",") || query.contains("{")) return true;
        String lower = query.toLowerCase();
        if (SMALI_KEYWORDS.contains(lower)) return true;
        // Literals or register ranges
        char first = query.charAt(0);
        return !Character.isLetter(first) && first != 'L';
    }

    /**
     * The pool pre-filter can only skip a class when the whole query provably occurs
     * inside the dex string pool. The generated smali text also contains characters
     * produced by the writer that never live in the pool, so a query carrying one of
     * them may span a pool string and a generated token (e.g. {@code renameTo(} joins
     * the pooled method name with the generated parameter list). Such queries must be
     * matched against the smali text itself instead of being skipped.
     */


    static boolean contains(String text, String query, boolean matchCase) {
        return text != null && (matchCase ? text.contains(query) : containsIgnoreCase(text, query));
    }

    static String generateSmaliOptimized(SearchTask task, ClassDef classDef) throws Exception {
        String body = SharedSmaliUtils.disassembleClass(classDef);

        String dexFileName = "unknown.dex";
        if (task.editorActivity.classTree != null) {
            dexFileName = task.editorActivity.classTree.findDexFileNameForClass(classDef);
        }
        StringBuilder sb = new StringBuilder(body.length() + 32);
        sb.append("# ").append(dexFileName).append("\n\n").append(body);
        return sb.toString();
    }

    static String generateSmali(SearchTask task, ClassDef classDef) throws Exception {
        if (task.editorActivity.classTree != null) {
            String type = classDef.getType();
            String typeKey = type.substring(1, type.length() - 1);
            // Declaration searches must use the same source the editor
            // displays, including unsaved whitespace and added lines.
            String edited = task.openEditorsContent.get(typeKey);
            if (edited != null) return edited;
            String pending = task.editorActivity.classTree.getPendingSmaliMap().get(typeKey);
            if (pending != null) {
                pending = SmaliHelper.stripSmaliHeader(pending);
                String dexFileName = task.editorActivity.classTree.findDexFileNameForClass(classDef);
                return "# " + dexFileName + "\n\n" + pending;
            }
            return task.editorActivity.classTree.getSmaliByType(classDef);
        }
        return generateSmaliOptimized(task, classDef);
    }

    static String generateSmaliSafe(SearchTask task, ClassDef classDef) {
        try {
            return generateSmali(task, classDef);
        } catch (Exception e) {
            return "";
        }
    }

    static int countNewlines(String text, int from, int to) {
        int count = 0; int end = Math.min(to, text.length());
        for (int i = Math.max(0, from); i < end; i++)
            if (text.charAt(i) == '\n') count++;
        return count;
    }

    static void preHighlightSnippet(TreeNode node, String query) {
        if (query == null || query.isEmpty()) return; String text = node.getName(); String lowerText = text.toLowerCase(); String lowerQuery = query.toLowerCase(); int firstMatch = lowerText.indexOf(lowerQuery);

        if (firstMatch != -1) {
            // Priority to highlighted part: center it in the snippet
            int contextBefore = 40, contextAfter = 60;
            int startLimit = Math.max(0, firstMatch - contextBefore);
            int endLimit = Math.min(text.length(), firstMatch + query.length() + contextAfter);

            String prefix = (startLimit > 0) ? "..." : "";
            String suffix = (endLimit < text.length()) ? "..." : "";
            String displayText = prefix + text.substring(startLimit, endLimit).replace("\n", " ").replace("\r", " ") + suffix;
            
            SpannableString spannable = new SpannableString(displayText);
            String lowerDisplay = displayText.toLowerCase();
            int s = 0;
            while ((s = lowerDisplay.indexOf(lowerQuery, s)) != -1) {
                spannable.setSpan(new BackgroundColorSpan(0xFFB3E5FC), s, s + query.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                s += query.length();
            }
            node.setCachedSpannedName(spannable);
        } else {
            String cleanText = text.replace("\n", " ").replace("\r", " ");
            node.setCachedSpannedName(cleanText);
        }
    }

    static boolean containsIgnoreCase(String str, String searchStr) {
        if (str == null || searchStr == null) return false;
        final int length = searchStr.length();
        if (length == 0) return true;
        for (int i = str.length() - length; i >= 0; i--)
            if (str.regionMatches(true, i, searchStr, 0, length)) return true;
        return false;
    }
}
