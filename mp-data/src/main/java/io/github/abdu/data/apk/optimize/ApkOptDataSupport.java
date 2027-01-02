package io.github.abdu.data.apk.optimize;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.IOException;

import io.github.abdu.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdu.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdu.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdu.domain.apk.optimize.ApkOptLoggerFactory;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.TransferControl;

/** Package-private callback and transfer plumbing for APK optimize adapters. */
final class ApkOptDataSupport {

    private ApkOptDataSupport() {
    }

    static boolean isCancelled(ApkOptTaskControl control) {
        return control != null && control.isCancelled();
    }

    static void checkpoint(TransferControl transfer, ApkOptTaskControl control) {
        ApkOptLoggerFactory.checkpoint(transfer, control);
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
