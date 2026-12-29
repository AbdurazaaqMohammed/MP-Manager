package io.github.abdurazaaqmohammed.data.apk.optimize;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Package-private callback and transfer plumbing for APK optimize adapters. */
final class ApkOptDataSupport {

    private ApkOptDataSupport() {
    }

    static boolean isCancelled(ApkOptTaskControl control) {
        return control != null && control.isCancelled();
    }

    static void checkpoint(TransferControl transfer, ApkOptTaskControl control) {
        if (control != null && control.isCancelled()) {
            if (transfer != null) transfer.cancel();
            throw new CancellationException("Operation cancelled");
        }
        if (transfer != null) transfer.checkpoint();
    }

    static APKLogger logger(final ApkOptLogCallback log, final ApkOptProgressCallback progress,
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

    static void copyFile(File source, File destination) throws IOException {
        FileUtils.copyFile(source, destination);
    }
}
