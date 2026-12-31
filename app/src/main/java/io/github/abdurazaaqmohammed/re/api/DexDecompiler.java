package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Decompilation API over the decompiler engine (JADX today).
 *
 * <p>Callers hand over input files and get Java source text back. Engine types
 * stay inside the implementation. Obtain an instance through
 * {@link ReGateway#dexDecompiler()}.
 */
public interface DexDecompiler {

    /**
     * Decompiles one class from the given inputs. Class names may be dot form
     * or descriptor form. Returns null when the class is not present.
     * Throws IOException when the decompiler fails on a present class.
     */
    String decompileClass(List<File> inputFiles, String classNameOrDesc) throws IOException;

    /**
     * Decompiles one class out of a single dex file. Returns engine output
     * when the engine decompiles cleanly. Returns a structured fallback view
     * when the class is present but the engine fails on it. Returns the
     * sentinel string "// Class not found: " plus the class name when the
     * class is absent. Throws IOException when the file is missing or the
     * engine fails and no fallback is available.
     */
    String decompileClassFromFile(File dexFile, String className) throws IOException;

    /** Receives one decompiled class. */
    interface ClassExportConsumer {
        void accept(String entryName, String code, int completed, int total) throws IOException;
    }

    /** Reports cancellation. Null means never cancelled. */
    interface CancellationCheck {
        boolean isCancelled();
    }

    /** Outcome of a batch decompile. */
    final class BatchResult {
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

        public BatchResult(int totalClasses, int exportedCount, int failedCount,
                           boolean cancelled, Throwable firstError) {
            this.totalClasses = totalClasses;
            this.exportedCount = exportedCount;
            this.failedCount = failedCount;
            this.cancelled = cancelled;
            this.firstError = firstError;
        }
    }

    /** Decompiles every class of the inputs, delivering each class to consumer. */
    BatchResult decompileAll(List<File> inputFiles, ClassExportConsumer consumer,
                             CancellationCheck cancellation, Runnable checkpoint) throws IOException;

    /** Descriptor to dot-separated class name. Pure text conversion. */
    static String toDotName(String name) {
        String s = name == null ? "" : name.trim();
        if (s.startsWith("L") && s.endsWith(";") && s.length() > 2) {
            s = s.substring(1, s.length() - 1);
        }
        return s.replace('/', '.');
    }

    /** Dot-separated class name to descriptor. Pure text conversion. */
    static String toDescriptor(String name) {
        String s = name == null ? "" : name.trim();
        if (s.startsWith("L") && s.endsWith(";")) {
            return s;
        }
        return "L" + s.replace('.', '/') + ";";
    }
}
