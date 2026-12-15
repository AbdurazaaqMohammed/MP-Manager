package io.github.abdurazaaqmohammed.re.compare;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Pure Java helpers coordinating background cache export and atomic move for CompareDexActivity. */
final class CompareDexExportSupport {

    private static final int IO_BUFFER_SIZE = 131072;
    private static final long STALE_CACHE_MAX_AGE_MS = 3600_000L;

    private CompareDexExportSupport() {}

    /** Moves {@code cacheFile} to {@code targetFile}, falling back to stream+delete across filesystems. */
    static void moveExportFile(File cacheFile, File targetFile) throws IOException {
        if (cacheFile == null || targetFile == null) {
            throw new IOException("Missing export path");
        }
        if (cacheFile.getAbsolutePath().equals(targetFile.getAbsolutePath())) return;
        File parent = targetFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        if (!targetFile.exists() && cacheFile.renameTo(targetFile)) return;

        File staging = new File(parent != null ? parent : cacheFile.getParentFile(),
                "." + targetFile.getName() + "." + System.nanoTime() + ".tmp");
        try (InputStream in = new BufferedInputStream(new FileInputStream(cacheFile), IO_BUFFER_SIZE);
             OutputStream out = new BufferedOutputStream(new FileOutputStream(staging), IO_BUFFER_SIZE)) {
            byte[] buf = new byte[IO_BUFFER_SIZE];
            int r;
            while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
            out.flush();
        } catch (IOException e) {
            deleteQuietly(staging);
            throw e;
        }
        if (targetFile.exists() && !targetFile.delete()) {
            deleteQuietly(staging);
            throw new IOException("Cannot replace existing file: " + targetFile.getAbsolutePath());
        }
        if (!staging.renameTo(targetFile)) {
            deleteQuietly(staging);
            throw new IOException("Failed to finalize file: " + targetFile.getAbsolutePath());
        }
        deleteQuietly(cacheFile);
    }

    /** Deletes temporary export files older than one hour from {@code cacheDir}. */
    static void cleanupStaleExportCache(File cacheDir) {
        if (cacheDir == null || !cacheDir.isDirectory()) return;
        File[] children = cacheDir.listFiles();
        if (children == null) return;
        long cutoff = System.currentTimeMillis() - STALE_CACHE_MAX_AGE_MS;
        for (File child : children) {
            if (child.isFile() && child.lastModified() < cutoff) {
                deleteQuietly(child);
            }
        }
    }

    /** Best-effort file deletion ignoring missing files. */
    static void deleteQuietly(File f) {
        if (f != null && f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    /** Thread-safe coordinator between background cache generation and Save-As picker confirmation. */
    static final class PendingSaveExport {
        enum Action {NONE, MOVE_TO_TARGET, SHOW_ERROR, CLEANUP_CACHE, WAIT_FOR_CACHE}

        final File cacheFile;
        private boolean generationDone;
        private boolean cancelled;
        private boolean finalized;
        private File chosenTarget;
        private Throwable error;
        private Runnable dismissWaitingUi;

        PendingSaveExport(File cacheFile) {
            this.cacheFile = cacheFile;
        }

        synchronized boolean isCancelled() {
            return cancelled;
        }

        synchronized Action onCacheGenerated(Throwable error) {
            this.generationDone = true;
            this.error = error;
            if (cancelled) {
                finalized = true;
                return Action.CLEANUP_CACHE;
            }
            if (finalized || chosenTarget == null) return Action.NONE;
            finalized = true;
            return error != null ? Action.SHOW_ERROR : Action.MOVE_TO_TARGET;
        }

        synchronized Action onTargetChosen(File target) {
            if (cancelled) return Action.NONE;
            this.chosenTarget = target;
            if (!generationDone) return Action.WAIT_FOR_CACHE;
            if (finalized) return Action.NONE;
            finalized = true;
            return error != null ? Action.SHOW_ERROR : Action.MOVE_TO_TARGET;
        }

        synchronized Action onUserCancelled() {
            if (cancelled || chosenTarget != null || finalized) return Action.NONE;
            cancelled = true;
            if (generationDone) {
                finalized = true;
                return Action.CLEANUP_CACHE;
            }
            return Action.NONE;
        }

        synchronized Action onWaitingCancelled() {
            if (cancelled || finalized) return Action.NONE;
            cancelled = true;
            dismissWaitingUi = null;
            if (generationDone) {
                finalized = true;
                return Action.CLEANUP_CACHE;
            }
            return Action.NONE;
        }

        synchronized boolean attachWaitingDismiss(Runnable dismissCallback) {
            if (generationDone || cancelled || finalized) return false;
            this.dismissWaitingUi = dismissCallback;
            return true;
        }

        void dismissWaiting() {
            Runnable callback;
            synchronized (this) {
                callback = dismissWaitingUi;
                dismissWaitingUi = null;
            }
            if (callback != null) {
                try {
                    callback.run();
                } catch (Exception ignored) {
                }
            }
        }

        synchronized File getChosenTarget() {
            return chosenTarget;
        }

        synchronized Throwable getError() {
            return error;
        }
    }
}
