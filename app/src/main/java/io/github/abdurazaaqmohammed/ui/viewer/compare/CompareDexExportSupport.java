package io.github.abdurazaaqmohammed.ui.viewer.compare;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.compare.dex.DexExportFallback;
import io.github.abdurazaaqmohammed.domain.compare.dex.DexExportPort;

/** Helpers coordinating background cache export and atomic move for CompareDexActivity. */
public final class CompareDexExportSupport {

    private CompareDexExportSupport() {}

    private static DexExportPort exportPort() {
        try {
            return ServiceLocator.get().compareDexExport();
        } catch (IllegalStateException notInitialized) {
            // Pure JVM unit tests call these frozen helpers before App.onCreate binds ServiceLocator.
            return new DexExportFallback();
        }
    }

    /** Moves {@code cacheFile} to {@code targetFile}, falling back to stream+delete across filesystems. */
    public static void moveExportFile(File cacheFile, File targetFile) throws IOException {
        exportPort().moveExportFile(cacheFile, targetFile);
    }

    /** Deletes temporary export files older than one hour from {@code cacheDir}. */
    static void cleanupStaleExportCache(File cacheDir) {
        exportPort().cleanupStaleExportCache(cacheDir);
    }

    /** Best-effort file deletion ignoring missing files. */
    static void deleteQuietly(File f) {
        exportPort().deleteQuietly(f);
    }

    /** Thread-safe coordinator between background cache generation and Save-As picker confirmation. */
    public static final class PendingSaveExport {
        public enum Action {NONE, MOVE_TO_TARGET, SHOW_ERROR, CLEANUP_CACHE, WAIT_FOR_CACHE}

        final File cacheFile;
        private final io.github.abdurazaaqmohammed.domain.compare.dex.PendingSaveExport delegate;

        public PendingSaveExport(File cacheFile) {
            this.cacheFile = cacheFile;
            this.delegate = exportPort().newPendingSave(cacheFile);
        }

        synchronized boolean isCancelled() {
            return delegate.isCancelled();
        }

        public synchronized Action onCacheGenerated(Throwable error) {
            return toAction(delegate.onCacheGenerated(error));
        }

        public synchronized Action onTargetChosen(File target) {
            return toAction(delegate.onTargetChosen(target));
        }

        public synchronized Action onUserCancelled() {
            return toAction(delegate.onUserCancelled());
        }

        synchronized Action onWaitingCancelled() {
            return toAction(delegate.onWaitingCancelled());
        }

        public synchronized boolean attachWaitingDismiss(Runnable dismissCallback) {
            return delegate.attachWaitingDismiss(dismissCallback);
        }

        public void dismissWaiting() {
            delegate.dismissWaiting();
        }

        synchronized File getChosenTarget() {
            return delegate.getChosenTarget();
        }

        synchronized Throwable getError() {
            return delegate.getError();
        }

        private static Action toAction(
                io.github.abdurazaaqmohammed.domain.compare.dex.PendingSaveExport.Action action) {
            return Action.valueOf(action.name());
        }
    }
}
