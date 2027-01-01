package io.github.abdurazaaqmohammed.re.impl.apktools.optimize;

import com.reandroid.apk.APKLogger;

import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLoggerFactory;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Shared adapter glue between domain callbacks and engine logger/transfer tokens.
 * Call it from core bridges and data adapters. */
public final class ApkOptBridgeSupport {
    private ApkOptBridgeSupport() {
    }

    static void checkpoint(TransferControl transfer, ApkOptTaskControl control) {
        if (control != null && control.isCancelled()) {
            if (transfer != null) transfer.cancel();
            throw new CancellationException("Operation cancelled");
        }
        if (transfer != null) transfer.checkpoint();
    }

    public static APKLogger logger(final ApkOptLogCallback log, final ApkOptProgressCallback progress,
                            final TransferControl transfer, final ApkOptTaskControl control) {
        return ApkOptLoggerFactory.logger(log, progress, transfer, control);
    }
}
