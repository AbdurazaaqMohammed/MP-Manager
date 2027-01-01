package io.github.abdurazaaqmohammed.domain.apk.optimize;

import com.reandroid.apk.APKLogger;

import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Shared adapter glue between domain callbacks and engine logger tokens.
 * Call it from core bridges and data adapters. */
public final class ApkOptLoggerFactory {
    private ApkOptLoggerFactory() {
    }

    public static void checkpoint(TransferControl transfer, ApkOptTaskControl control) {
        if (control != null && control.isCancelled()) {
            if (transfer != null) transfer.cancel();
            throw new CancellationException("Operation cancelled");
        }
        if (transfer != null) transfer.checkpoint();
    }

    public static APKLogger logger(final ApkOptLogCallback log, final ApkOptProgressCallback progress,
                            final TransferControl transfer, final ApkOptTaskControl control) {
        return new APKLogger() {
            @Override
            public void logMessage(String msg) {
                checkpoint(transfer, control);
                if (log != null && msg != null) log.onLog(msg);
            }

            @Override
            public void logError(String msg, Throwable tr) {
                if (tr != null && (tr instanceof CancellationException
                        || tr instanceof InterruptedException)) {
                    return;
                }
                checkpoint(transfer, control);
                if (log != null) {
                    log.onLog(msg != null ? msg : (tr != null ? String.valueOf(tr.getMessage()) : ""));
                }
            }

            @Override
            public void logVerbose(String msg) {
                checkpoint(transfer, control);
                if (log != null && msg != null) log.onLog(msg);
            }

            @Override
            public void onProgress(int done, int total) {
                checkpoint(transfer, control);
                if (progress != null) progress.onProgress(done, total);
            }

            @Override
            public void checkCancelled() {
                checkpoint(transfer, control);
            }

            @Override
            public boolean isCancelled() {
                return (transfer != null && transfer.isCancelled())
                        || (control != null && control.isCancelled());
            }
        };
    }

    /** No-op log sink for callers that need a non-null logger. */
    public static final APKLogger NOOP_LOGGER = new APKLogger() {
        @Override public void logMessage(String msg) { }
        @Override public void logError(String msg, Throwable tr) { }
        @Override public void logVerbose(String msg) { }
    };

    public static APKLogger toLogger(java.util.function.Consumer<String> log) {
        if (log == null) return NOOP_LOGGER;
        return new com.reandroid.apk.APKLogger() {
            @Override public void logMessage(String msg) { log.accept(msg); }
            @Override public void logError(String msg, Throwable tr) {
                String suffix = tr != null && tr.getMessage() != null && !tr.getMessage().isEmpty()
                        ? ": " + tr.getMessage() : "";
                log.accept(String.valueOf(msg) + suffix);
            }
            @Override public void logVerbose(String msg) { log.accept(msg); }
        };
    }
}
