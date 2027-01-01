package io.github.abdurazaaqmohammed.domain.compare.dex;

import java.io.File;

/** Thread-safe coordinator between background export generation and target confirmation. */
public final class PendingSaveHandle implements PendingSaveExport {
    private final File cacheFile;
    private boolean generationDone;
    private boolean cancelled;
    private boolean finalized;
    private File chosenTarget;
    private Throwable error;
    private Runnable dismissWaitingUi;

    public PendingSaveHandle(File cacheFile) {
        this.cacheFile = cacheFile;
    }

    @Override
    public File getCacheFile() {
        return cacheFile;
    }

    @Override
    public synchronized boolean isCancelled() {
        return cancelled;
    }

    @Override
    public synchronized Action onCacheGenerated(Throwable error) {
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

    @Override
    public synchronized Action onTargetChosen(File target) {
        if (cancelled) return Action.NONE;
        this.chosenTarget = target;
        if (!generationDone) return Action.WAIT_FOR_CACHE;
        if (finalized) return Action.NONE;
        finalized = true;
        return error != null ? Action.SHOW_ERROR : Action.MOVE_TO_TARGET;
    }

    @Override
    public synchronized Action onUserCancelled() {
        if (cancelled || chosenTarget != null || finalized) return Action.NONE;
        cancelled = true;
        if (generationDone) {
            finalized = true;
            return Action.CLEANUP_CACHE;
        }
        return Action.NONE;
    }

    @Override
    public synchronized Action onWaitingCancelled() {
        if (cancelled || finalized) return Action.NONE;
        cancelled = true;
        dismissWaitingUi = null;
        if (generationDone) {
            finalized = true;
            return Action.CLEANUP_CACHE;
        }
        return Action.NONE;
    }

    @Override
    public synchronized boolean attachWaitingDismiss(Runnable dismissCallback) {
        if (generationDone || cancelled || finalized) return false;
        this.dismissWaitingUi = dismissCallback;
        return true;
    }

    @Override
    public void dismissWaiting() {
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

    @Override
    public synchronized File getChosenTarget() {
        return chosenTarget;
    }

    @Override
    public synchronized Throwable getError() {
        return error;
    }
}
