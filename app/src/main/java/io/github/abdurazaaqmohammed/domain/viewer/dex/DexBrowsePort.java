package io.github.abdurazaaqmohammed.domain.viewer.dex;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Read-only port for browsing classes, fields, and methods inside a DEX file
 * or an APK/ZIP archive of DEX entries, plus on-demand class decompilation
 * and preview helpers.
 */
public interface DexBrowsePort {

    /** Indexes all classes in a DEX or multi-DEX container with progress callbacks. */
    Report analyze(File source, Progress progress);

    /** Describes one class's supertype, interfaces, methods and fields, or null if absent. */
    Detail describe(File source, String type);

    /** Returns the available decompilation backends in display order. */
    Backend[] backends();

    /** Decompiles a single class to Java source using the chosen backend. */
    String decompileClass(File containerOrDexFile, String dexEntryName,
                          String classDescriptorOrDotName, Backend backend) throws IOException;

    /** Converts a DEX descriptor such as Ljava/lang/String; to java.lang.String. */
    String descriptorToDotName(String name);

    /** Truncates source text for preview display while keeping a notice. */
    String truncateForPreview(String javaCode, int maxChars);

    /** Maximum preview characters used by the decompiled class dialog. */
    int maxPreviewChars();

    /** Picks a writable output directory between preferred and fallback. */
    File resolveWritableOutputDir(File preferredDir, File fallbackDir);

    /** Builds a sanitized {@code .java} output file name for a class. */
    File buildSafeOutputFile(File parentDir, String classDescriptorOrDotName);

    /** True when a decompilation failure represents user or thread cancellation. */
    boolean isCancellation(Throwable error);

    /** Progress callback while indexing multiple DEX entries. */
    interface Progress {
        void onProgress(int done, int total, String dexName);
    }

    /** Decompiler engine choices supported by the browser. */
    enum Backend {
        JADX("JADX"),
        CFR("CFR"),
        JD_CORE("JD-Core");

        public final String displayName;

        Backend(String displayName) {
            this.displayName = displayName;
        }
    }

    /** One class entry in the browser index. */
    final class ClassInfo {
        public final String type;
        public final String dex;
        public final int methods;
        public final int fields;
        public final String superType;
        public final String simpleName;

        public ClassInfo(String type, String dex, int methods, int fields,
                         String superType, String simpleName) {
            this.type = type;
            this.dex = dex;
            this.methods = methods;
            this.fields = fields;
            this.superType = superType;
            this.simpleName = simpleName;
        }

        public String simpleName() {
            return simpleName;
        }
    }

    /** Detailed member listing of one class. */
    final class Detail {
        public final String type;
        public final String superType;
        public final List<String> interfaces;
        public final List<String> methods;
        public final List<String> fields;
        public final String dex;

        public Detail(String type, String superType, List<String> interfaces,
                      List<String> methods, List<String> fields, String dex) {
            this.type = type;
            this.superType = superType;
            this.interfaces = immutableList(interfaces);
            this.methods = immutableList(methods);
            this.fields = immutableList(fields);
            this.dex = dex;
        }
    }

    /** Aggregated multi-DEX analysis report. */
    final class Report {
        public final File apk;
        public final List<String> dexNames;
        public final List<ClassInfo> classes;
        public final List<String> errors;
        public final int methodCount;
        public final int fieldCount;
        private final String summaryText;

        public Report(File apk, List<String> dexNames, List<ClassInfo> classes,
                      List<String> errors, int methodCount, int fieldCount,
                      String summaryText) {
            this.apk = apk;
            this.dexNames = immutableList(dexNames);
            this.classes = immutableList(classes);
            this.errors = immutableList(errors);
            this.methodCount = methodCount;
            this.fieldCount = fieldCount;
            this.summaryText = summaryText == null ? "" : summaryText;
        }

        public String summary() {
            return summaryText;
        }
    }

    private static <T> List<T> immutableList(List<T> source) {
        if (source == null || source.isEmpty()) return Collections.emptyList();
        return Collections.unmodifiableList(new ArrayList<>(source));
    }
}
