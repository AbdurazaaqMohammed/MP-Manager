package io.github.abdurazaaqmohammed.util.io;

import java.io.File;
import java.util.concurrent.Future;

/**
 * Non-UI progress surface for long operations. The UI layer owns the
 * dialog manager and implements this port; :mp-core callers only see
 * the port. Follows the holder precedent (RepackOptimizeBridgeHolder).
 */
public interface ProgressPort {
    /** Control handle for pause and cancel cooperation. */
    TransferControl control();

    /** True once the user asked to cancel. */
    boolean isCancelling();

    /** Sets the total progress pair. Fluent. */
    ProgressPort setProgress(int progress, int max);

    /** Sets the done and total counters. Fluent. */
    ProgressPort setItems(int done, int total);

    /** Sets the status line text. Fluent. */
    ProgressPort setText(String text);

    /** Sets the status text from a resource id with an append suffix. */
    void setText(int id, String append);

    /** Sets the current file label by name. Fluent. */
    ProgressPort setFile(String name);

    /** Sets the current file label by file. Fluent. */
    ProgressPort setFile(File file);

    /** Registers a cancel callback. Fluent. */
    ProgressPort onCancel(Runnable action);

    /** Binds a future so cancel unblocks it. Fluent. */
    ProgressPort bindFuture(Future<?> future);

    /** Marks the operation finished. */
    void onFinished();

    /** Sets whether the cancel control is active. Fluent. */
    ProgressPort setControllable(boolean controllable);

    /** Sets whether cancel is allowed. Fluent. */
    ProgressPort setCancellable(boolean cancellable);

    /** Sets whether the surface can be hidden. Fluent. */
    ProgressPort setHideable(boolean hideable);

    /** Sets the operation label line. Fluent. */
    ProgressPort setOperation(String label);

    /** Sets whether cancel needs confirmation. Fluent. */
    ProgressPort setConfirmCancel(boolean confirmCancel);

    /** Sets the byte counters for transfer progress. Fluent. */
    ProgressPort setBytes(long done, long total);

    /** Shows the progress surface. Fluent. */
    ProgressPort show();

    /** Returns a logger that routes apk-library messages into this surface. */
    com.reandroid.apk.APKLogger getLogger();

    /** Returns a copy listener that feeds file counts into this surface. */
    FileUtils.TransferListener listener();

    /** Dismisses the dialog. */
    void dismiss();

    /** Cancels the operation. */
    void cancel();
}
