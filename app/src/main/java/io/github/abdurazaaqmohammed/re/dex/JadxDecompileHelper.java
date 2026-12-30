package io.github.abdurazaaqmohammed.re.dex;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.SafePath;
import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;

/**
 * Batch JADX decompilation helpers for DEX/APK export.
 *
 * <p>Android-safe JADX args, ART plugin-load recovery, and Zip-Slip path sanitization patterns
 * adapted from OpenManager (GPL-3.0, uamo11/OpenManager).</p>
 */

public final class JadxDecompileHelper {

    private JadxDecompileHelper() {}

    public interface ClassExportConsumer {
        void accept(String sanitizedRelativePath, String javaSource, int completed, int total) throws IOException;
    }

    public interface CancellationCheck {
        boolean isCancelled();
    }

    public static final class BatchResult {
        public final int totalClasses;
        public final int exportedCount;
        public final int failedCount;
        public final boolean cancelled;
        public final Throwable firstError;

        public BatchResult(int totalClasses, int exportedCount, boolean cancelled) {
            this(totalClasses, exportedCount, 0, cancelled, null);
        }

        public BatchResult(int totalClasses, int exportedCount, int failedCount, boolean cancelled) {
            this(totalClasses, exportedCount, failedCount, cancelled, null);
        }

        public BatchResult(int totalClasses, int exportedCount, int failedCount, boolean cancelled, Throwable firstError) {
            this.totalClasses = totalClasses;
            this.exportedCount = exportedCount;
            this.failedCount = failedCount;
            this.cancelled = cancelled;
            this.firstError = firstError;
        }
    }

    public static BatchResult decompileAllTo(List<File> inputFiles,
                                             ClassExportConsumer consumer,
                                             CancellationCheck cancellation) throws IOException {
        return decompileAllTo(inputFiles, consumer, cancellation, null);
    }

    public static BatchResult decompileAllTo(List<File> inputFiles,
                                             ClassExportConsumer consumer,
                                             CancellationCheck cancellation,
                                             Runnable checkpoint) throws IOException {
        if (inputFiles == null || inputFiles.isEmpty()) {
            return new BatchResult(0, 0, false);
        }
        try (JadxDecompiler decompiler = openDecompiler(inputFiles)) {
            List<JavaClass> classes = decompiler.getClasses();
            int total = classes.size();
            int exported = 0;
            int failed = 0;
            Throwable firstError = null;
            for (int i = 0; i < total; i++) {
                if (cancellation != null && cancellation.isCancelled()) {
                    return new BatchResult(total, exported, failed, true, firstError);
                }
                if (checkpoint != null) {
                    try {
                        checkpoint.run();
                    } catch (CancellationException | io.github.abdurazaaqmohammed.util.io.TransferCancelledException e) {
                        return new BatchResult(total, exported, failed, true, firstError);
                    }
                }
                if (cancellation != null && cancellation.isCancelled()) {
                    return new BatchResult(total, exported, failed, true, firstError);
                }
                JavaClass cls = classes.get(i);
                try {
                    String name = cls.getFullName();
                    if (name == null || name.isEmpty()) {
                        failed++;
                        continue;
                    }
                    String code;
                    try {
                        code = JadxLoader.decompileSource(cls);
                    } catch (Exception | LinkageError e) {
                        if (firstError == null) firstError = e;
                        failed++;
                        continue;
                    }
                    consumer.accept(sanitizeRelativeSourcePath(name), code, i + 1, total);
                    exported++;
                } finally {
                    try {
                        cls.unload();
                    } catch (Exception ignored) {
                    }
                }
            }
            return new BatchResult(total, exported, failed, false, firstError);
        } catch (CancellationException e) {
            return new BatchResult(0, 0, 0, true);
        }
    }

    public static JadxDecompiler openDecompiler(List<File> inputFiles) {
        return JadxLoader.openDecompiler(inputFiles);
    }

    public static void deleteRecursively(File target) {
        FileUtils.deleteTree(target, null);
    }

    public static String sanitizeRelativeSourcePath(String rawClassName) {
        if (rawClassName == null || rawClassName.trim().isEmpty()) {
            return "UnknownClass.java";
        }
        String normalized = rawClassName.trim();
        if (normalized.startsWith("L") && normalized.endsWith(";") && normalized.length() > 2) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        if (normalized.endsWith(".java")) {
            normalized = normalized.substring(0, normalized.length() - 5);
        }
        String replaced = normalized.replace('\\', '/').replace('.', '/');
        String[] rawSegments = replaced.split("/");
        List<String> safeSegments = new ArrayList<>(rawSegments.length);
        for (String seg : rawSegments) {
            if (seg == null) continue;
            StringBuilder clean = new StringBuilder(seg.length());
            for (int k = 0; k < seg.length(); k++) {
                char c = seg.charAt(k);
                if (c == '\0' || c == ':' || c == '*' || c == '?' || c == '"' || c == '<' || c == '>' || c == '|') {
                    clean.append('_');
                } else {
                    clean.append(c);
                }
            }
            String s = clean.toString().trim();
            if (s.isEmpty() || ".".equals(s) || "..".equals(s)) continue;
            safeSegments.add(s);
        }
        return safeSegments.isEmpty() ? "UnknownClass.java" : String.join("/", safeSegments) + ".java";
    }

    public static File resolveSafeChild(File targetDir, String rawRelativePath) throws IOException {
        String safeRel = sanitizeRelativeSourcePath(rawRelativePath);
        return SafePath.resolveSafeChild(targetDir, safeRel);
    }
}
