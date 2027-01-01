package io.github.abdurazaaqmohammed.data.apk.optimize;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLoggerFactory;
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

    /** Delegate to the shared domain factory. Keep data callers unchanged. */
    static APKLogger logger(final ApkOptLogCallback log, final ApkOptProgressCallback progress,
                            final TransferControl transfer, final ApkOptTaskControl control) {
        return ApkOptLoggerFactory.logger(log, progress, transfer, control);
    }

    static void copyFile(File source, File destination) throws IOException {
        FileUtils.copyFile(source, destination);
    }
}
