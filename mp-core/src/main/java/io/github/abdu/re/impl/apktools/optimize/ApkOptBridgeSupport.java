package io.github.abdu.re.impl.apktools.optimize;

import com.reandroid.apk.APKLogger;

import io.github.abdu.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdu.domain.apk.optimize.ApkOptLoggerFactory;
import io.github.abdu.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdu.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdu.util.io.TransferControl;

/** Shared adapter glue between domain callbacks and engine logger/transfer tokens.
 * Call it from core bridges and data adapters. */
public final class ApkOptBridgeSupport {
    private ApkOptBridgeSupport() {
    }

    static void checkpoint(TransferControl transfer, ApkOptTaskControl control) {
        ApkOptLoggerFactory.checkpoint(transfer, control);
    }

    public static APKLogger logger(final ApkOptLogCallback log, final ApkOptProgressCallback progress,
                            final TransferControl transfer, final ApkOptTaskControl control) {
        return ApkOptLoggerFactory.logger(log, progress, transfer, control);
    }
}
