package io.github.abdurazaaqmohammed.data.editor.dex;

import io.github.abdurazaaqmohammed.domain.editor.DexImageRepository;
import io.github.abdurazaaqmohammed.domain.editor.DexImageSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.DexSaveResult;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * DEX final-bytes repository backed by one DEX workspace directory.
 * Commits the compiled snapshot: serialize per document id, compile
 * through {@link DexImageCompiler}, then replace the DEX file with
 * backup, fsync, and atomic rename. The result carries the snapshot
 * generation, never a later live generation.
 * Callers own the thread choice: this class does not jump threads and
 * completes the returned future on the calling thread. The composition
 * root invokes it from a background executor.
 */
public final class ClassTreeDexImageRepository implements DexImageRepository {

    private final DexImageCompiler compiler;
    private final DexWorkspaceLayout layout;
    private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public ClassTreeDexImageRepository(DexImageCompiler compiler, DexWorkspaceLayout layout) {
        this.compiler = compiler;
        this.layout = layout;
    }

    @Override
    public CompletableFuture<DexSaveResult> commitImage(DexImageSnapshot snapshot) {
        ReentrantLock lock = lockFor(snapshot.documentId().value());
        lock.lock();
        try {
            return CompletableFuture.completedFuture(commitLocked(snapshot));
        } finally {
            lock.unlock();
        }
    }

    /**
     * Atomically replaces the deletedclasses.json sidecar.
     * Writes to a temp file in the same directory, syncs it, then
     * renames it over the target. Never truncates the live file.
     */
    public void persistDeletedClassesJson(String json) throws IOException {
        File target = layout.deletedClassesJson();
        File dir = target.getParentFile();
        if (dir != null && !dir.exists() && !dir.mkdirs()) {
            throw new IOException("Cannot create workspace directory: " + dir);
        }
        File temp = new File(dir, target.getName() + ".tmp" + System.nanoTime());
        try {
            writeAndSync(temp, json.getBytes(StandardCharsets.UTF_8));
            moveAtomically(temp, target);
        } catch (IOException e) {
            temp.delete();
            throw e;
        }
    }

    private DexSaveResult commitLocked(DexImageSnapshot snapshot) {
        String name = snapshot.dexFileName();
        try {
            File target = layout.dexFile(name);
            File dir = target.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) {
                throw new IOException("Cannot create workspace directory: " + dir);
            }
            // Compile inside the per-document critical section, so the
            // bytes on disk match the generation this snapshot carries.
            byte[] bytes = compiler.compile(snapshot);

            File temp = new File(dir, name + ".tmp" + System.nanoTime());
            File backup = new File(target.getAbsolutePath() + ".bak");
            boolean madeBackup = false;
            boolean committed = false;
            try {
                writeAndSync(temp, bytes);
                if (target.exists() && !backup.exists()) {
                    // Keep the last known-good bytes once. A stale backup
                    // from an earlier commit stays untouched.
                    madeBackup = renameOrCopy(target, backup);
                }
                moveAtomically(temp, target);
                committed = true;
            } finally {
                if (!committed) {
                    temp.delete();
                    if (madeBackup) {
                        renameOrCopy(backup, target);
                    }
                }
            }
            // The persisted generation is the compiled snapshot's
            // generation. Do not read a live generation here.
            return new DexSaveResult(SaveResult.Status.SAVED, null,
                    snapshot.baseRevision(), snapshot.baseRevision(),
                    name, snapshot.generationSnapshot());
        } catch (Throwable failure) {
            if (TransferCancelledException.isCancellation(failure)) {
                // User-cancel: report CANCELLED with no failure, like the
                // legacy tab save. The document stays dirty.
                return new DexSaveResult(SaveResult.Status.CANCELLED, null,
                        snapshot.baseRevision(), -1L, name, -1L);
            }
            // Typed failure: the document stays dirty and the caller
            // decides whether to re-offer the save.
            return new DexSaveResult(SaveResult.Status.FAILED, failure,
                    snapshot.baseRevision(), -1L, name, -1L);
        }
    }

    /** Writes the bytes and forces them to disk before any rename. */
    private static void writeAndSync(File file, byte[] bytes) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
            out.flush();
            out.getFD().sync();
        }
    }

    private static void moveAtomically(File from, File to) throws IOException {
        try {
            Files.move(from.toPath(), to.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static boolean renameOrCopy(File from, File to) throws IOException {
        if (from.renameTo(to)) return true;
        try (InputStream in = new FileInputStream(from);
             FileOutputStream out = new FileOutputStream(to)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
            out.getFD().sync();
        }
        if (!from.delete() && from.exists()) {
            throw new IOException("Cannot remove old file: " + from);
        }
        return true;
    }

    private ReentrantLock lockFor(String documentIdValue) {
        return locks.computeIfAbsent(documentIdValue, k -> new ReentrantLock());
    }
}
