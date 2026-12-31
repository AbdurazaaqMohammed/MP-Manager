package io.github.abdurazaaqmohammed.data.editor.hex;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.List;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.domain.editor.hex.HexFileStore;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * File adapter for hex editor saves.
 * Callers bind privileged file operations through {@link Ops} at the composition root.
 * Callers run save methods on a background thread.
 */
public class HexFileStoreAdapter implements HexFileStore {

    /** Privileged file operations bound by the composition root. Keeps Context out of data.editor. */
    public interface Ops {
        boolean fileOpsOn();

        boolean exists(String path) throws IOException;

        void copyFile(String src, String dest) throws IOException;

        void preserveTime(String src, String dest);

        void writeBack(File staged, String originalAbsPath) throws IOException;

        /** Staging confirmation; the composition root binds the privilege-backed call. */
        default boolean stagingNeedsWriteConfirm(String path) {
            return false;
        }

        default String atomicSaveFailedMessage() {
            return "Could not replace the file safely. The original file has not been overwritten.";
        }
    }

    private final BooleanSupplier genBackup;
    private final Ops ops;

    public HexFileStoreAdapter(BooleanSupplier genBackup, Ops ops) {
        this.genBackup = genBackup != null ? genBackup : () -> false;
        this.ops = ops;
    }

    @Override
    public boolean needsWriteConfirm(String rootOriginalPath) {
        return ops.stagingNeedsWriteConfirm(rootOriginalPath);
    }

    @Override
    public void backupForSave(File file, String rootOriginalPath) {
        try {
            if (!genBackup.getAsBoolean()) return;
            if (rootOriginalPath != null) {
                if (ops != null && ops.fileOpsOn() && ops.exists(rootOriginalPath)) {
                    String backup = rootOriginalPath + ".bak";
                    if (!ops.exists(backup)) {
                        ops.copyFile(rootOriginalPath, backup);
                        ops.preserveTime(rootOriginalPath, backup);
                    }
                }
            } else if (file != null && file.isFile()) {
                FileUtils.backupOnce(file);
            }
        } catch (Exception ignored) {
            // Backup failures never block a save.
        }
    }

    @Override
    public void writeBytes(File file, List<Long> offsets, byte[] values) throws IOException {
        if (offsets.size() != values.length) {
            throw new IllegalArgumentException("offsets size must match values length");
        }
        try (RandomAccessFile out = new RandomAccessFile(file, "rw")) {
            for (int i = 0; i < values.length; i++) {
                out.seek(offsets.get(i));
                out.writeByte(values[i] & 0xFF);
            }
        }
    }

    @Override
    public void rebuildFile(File file, List<Long> sourceOffsets, List<Long> lengths,
                            List<byte[]> memoryBlocks, List<Integer> memoryOffsets) throws IOException {
        File temp = File.createTempFile("mp-hex-", ".tmp", file.getParentFile());
        try (RandomAccessFile source = new RandomAccessFile(file, "r");
             RandomAccessFile out = new RandomAccessFile(temp, "rw")) {
            out.setLength(0);
            byte[] buf = new byte[64 * 1024];
            int count = sourceOffsets.size();
            for (int i = 0; i < count; i++) {
                checkpointCancelled();
                long length = lengths.get(i);
                byte[] data = memoryBlocks.get(i);
                if (data != null) {
                    out.write(data, memoryOffsets.get(i), (int) length);
                    continue;
                }
                long remaining = length;
                long src = sourceOffsets.get(i);
                while (remaining > 0) {
                    checkpointCancelled();
                    source.seek(src);
                    int n = source.read(buf, 0, (int) Math.min(buf.length, remaining));
                    if (n <= 0) throw new IOException("Unexpected end of source file");
                    out.write(buf, 0, n);
                    src += n;
                    remaining -= n;
                }
            }
            checkpointCancelled();
        } catch (Throwable error) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw error;
        }
        if (cancelled()) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new TransferCancelledException("Hex save cancelled");
        }
        if (!temp.renameTo(file)) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new IOException(ops != null ? ops.atomicSaveFailedMessage()
                    : "Could not replace the file safely. The original file has not been overwritten.");
        }
    }

    @Override
    public void writeBack(File staged, String rootOriginalPath) throws IOException {
        if (rootOriginalPath == null) return;
        if (ops == null) throw new IOException("Privileged write-back is not available");
        ops.writeBack(staged, rootOriginalPath);
    }

    private static boolean cancelled() {
        return Thread.currentThread().isInterrupted();
    }

    private static void checkpointCancelled() throws TransferCancelledException {
        if (cancelled()) throw new TransferCancelledException("Hex save cancelled");
    }
}
