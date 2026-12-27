package io.github.abdurazaaqmohammed.domain.compare.dex;

import java.io.File;

/** Thread-safe coordinator between background export generation and target confirmation. */
public interface PendingSaveExport {
    enum Action { NONE, MOVE_TO_TARGET, SHOW_ERROR, CLEANUP_CACHE, WAIT_FOR_CACHE }

    File getCacheFile();

    boolean isCancelled();

    Action onCacheGenerated(Throwable error);

    Action onTargetChosen(File target);

    Action onUserCancelled();

    Action onWaitingCancelled();

    boolean attachWaitingDismiss(Runnable dismissCallback);

    void dismissWaiting();

    File getChosenTarget();

    Throwable getError();
}
