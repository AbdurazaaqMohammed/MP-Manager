package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.IOException;

/**
 * Pure progress and cancellation callback for long-running APK extract,
 * framework download, and signing operations. Callers override only the
 * methods they need; all callbacks run on the worker thread executing the
 * port call.
 */
public interface OperationProgress {

    /** Reports a human-readable status line (such as the current file name). */
    default void onMessage(String message) {
    }

    /** Reports completed units and total units for a transfer. */
    default void update(long done, long total) {
    }

    /**
     * Safe point between chunks or entries. Throw to abort the operation;
     * unchecked cancellation exceptions propagate unchanged.
     */
    default void checkpoint() throws IOException {
    }

    /** True when the caller asked to cancel the operation. */
    default boolean isCancelled() {
        return false;
    }
}
