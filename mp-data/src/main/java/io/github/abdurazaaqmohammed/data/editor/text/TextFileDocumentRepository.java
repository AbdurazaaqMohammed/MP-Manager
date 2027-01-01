package io.github.abdurazaaqmohammed.data.editor.text;

import io.github.abdurazaaqmohammed.domain.editor.DocumentRepository;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * File adapter for plain text document saves.
 * Callers run each call on a background executor.
 * This class serializes writes and completes each future on the calling thread.
 */
public class TextFileDocumentRepository implements DocumentRepository {

    /** Writes a staged file through an injected backend. */
    @FunctionalInterface
    public interface ElevatedWriter {
        void write(Path staged, Path target) throws Exception;
    }

    private final Path target;
    private final Supplier<TextFileEncoding> encoding;
    private final BooleanSupplier genBackup;
    private final TransferControl control;
    private final ElevatedWriter elevatedWriter;
    private final ReentrantLock lock = new ReentrantLock();

    public TextFileDocumentRepository(Path target, TextFileEncoding encoding,
                                      BooleanSupplier genBackup) {
        this(target, () -> encoding, genBackup, null, null);
    }

    public TextFileDocumentRepository(Path target, Supplier<TextFileEncoding> encoding,
                                      BooleanSupplier genBackup, TransferControl control,
                                      ElevatedWriter elevatedWriter) {
        this.target = Objects.requireNonNull(target, "target");
        this.encoding = Objects.requireNonNull(encoding, "encoding");
        this.genBackup = Objects.requireNonNull(genBackup, "genBackup");
        this.control = control;
        this.elevatedWriter = elevatedWriter;
    }

    @Override
    public CompletableFuture<SaveResult> save(DocumentSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        return CompletableFuture.completedFuture(write(snapshot, target, true, true));
    }

    @Override
    public CompletableFuture<SaveResult> saveCopy(DocumentSnapshot snapshot, Path copyTarget) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(copyTarget, "copyTarget");
        SaveResult result = write(snapshot, copyTarget, false, false);
        // Return no persisted revision so a caller never marks the source saved.
        return CompletableFuture.completedFuture(new SaveResult(result.status(),
                result.failure(), result.submittedRevision(), -1L));
    }

    private SaveResult write(DocumentSnapshot snapshot, Path dest,
                             boolean useBackup, boolean allowElevated) {
        long submitted = snapshot.revision();
        Path stage = null;
        lock.lock();
        try {
            checkpoint();
            TextFileEncoding enc = encoding.get();
            CharSequence text = snapshot.region(0, snapshot.length());
            // Validate encoding before backup or truncate.
            enc.validate(text);
            checkpoint();
            if (useBackup && genBackup.getAsBoolean()) {
                backupOnce(dest);
            }
            checkpoint();
            stage = createStage(dest);
            writePayload(enc, text, stage);
            checkpoint();
            if (!rename(stage, dest)) {
                copyStage(stage, dest);
            }
            checkpoint();
            return new SaveResult(SaveResult.Status.SAVED, null, submitted, submitted);
        } catch (Throwable failure) {
            if (isCancelled(failure)) {
                return cancelled(submitted);
            }
            if (allowElevated && elevatedWriter != null) {
                return writeElevated(snapshot, dest, submitted);
            }
            return new SaveResult(SaveResult.Status.FAILED, failure, submitted, -1L);
        } finally {
            deleteStage(stage);
            lock.unlock();
        }
    }

    private SaveResult writeElevated(DocumentSnapshot snapshot, Path dest, long submitted) {
        Path stage = null;
        try {
            checkpoint();
            TextFileEncoding enc = encoding.get();
            CharSequence text = snapshot.region(0, snapshot.length());
            enc.validate(text);
            stage = Files.createTempFile("text-elevated-", ".tmp");
            writePayload(enc, text, stage);
            checkpoint();
            elevatedWriter.write(stage, dest);
            checkpoint();
            return new SaveResult(SaveResult.Status.SAVED, null, submitted, submitted);
        } catch (Throwable failure) {
            if (isCancelled(failure)) {
                return cancelled(submitted);
            }
            return new SaveResult(SaveResult.Status.FAILED, failure, submitted, -1L);
        } finally {
            deleteStage(stage);
        }
    }

    private void writePayload(TextFileEncoding enc, CharSequence text, Path stage)
            throws IOException {
        try (OutputStream out = openOutput(stage)) {
            enc.write(text, out);
        }
    }

    private void copyStage(Path stage, Path dest) throws IOException {
        try (InputStream in = openInput(stage);
             OutputStream out = openOutput(dest)) {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                checkpoint();
                out.write(buffer, 0, read);
            }
        }
    }

    private void checkpoint() {
        if (control != null) control.checkpoint();
    }

    private boolean isCancelled(Throwable failure) {
        return TransferCancelledException.isCancellation(failure)
                || (control != null && control.isCancelled());
    }

    private static SaveResult cancelled(long submitted) {
        return new SaveResult(SaveResult.Status.CANCELLED, null, submitted, -1L);
    }

    Path createStage(Path dest) throws IOException {
        Path parent = dest.toAbsolutePath().getParent();
        if (parent == null) {
            return Files.createTempFile("." + dest.getFileName() + ".", ".mp.tmp");
        }
        if (!Files.isDirectory(parent)) {
            Files.createDirectories(parent);
        }
        return Files.createTempFile(parent, "." + dest.getFileName() + ".", ".mp.tmp");
    }

    boolean rename(Path stage, Path dest) {
        return stage.toFile().renameTo(dest.toFile());
    }

    OutputStream openOutput(Path path) throws IOException {
        return new FileOutputStream(path.toFile());
    }

    InputStream openInput(Path path) throws IOException {
        return new FileInputStream(path.toFile());
    }

    private static void backupOnce(Path original) {
        try {
            if (!Files.isRegularFile(original)) return;
            Path backup = original.resolveSibling(original.getFileName() + ".bak");
            if (Files.exists(backup)) return;
            FileTime modified = Files.getLastModifiedTime(original);
            Files.copy(original, backup);
            Files.setLastModifiedTime(backup, modified);
        } catch (Exception ignored) {
            // Backup failures never block a valid save.
        }
    }

    private static void deleteStage(Path stage) {
        if (stage == null) return;
        try {
            Files.deleteIfExists(stage);
        } catch (IOException ignored) {
            // Cleanup failure never replaces the save result.
        }
    }
}
