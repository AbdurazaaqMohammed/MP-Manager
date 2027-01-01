package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBinaryEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBinaryPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.io.TransferControlLink;

/** Delegates on-demand AAPT2 binary management through the binary engine port. */
public final class ApkOptBinaryImpl implements ApkOptBinaryPort {
    private final Context context;
    private final ApkOptBinaryEnginePort binaryEngine;

    public ApkOptBinaryImpl(Context context, ApkOptBinaryEnginePort binaryEngine) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        this.binaryEngine = binaryEngine;
    }

    @Override
    public boolean isReady() {
        return binaryEngine.isReady();
    }

    @Override
    public boolean isDownloaded() {
        return binaryEngine.isDownloaded();
    }

    @Override
    public File binary() {
        return binaryEngine.binary();
    }

    @Override
    public long mainOffset() {
        return binaryEngine.mainOffset();
    }

    @Override
    public String approximateSizeMb() {
        return binaryEngine.approximateSizeMb();
    }

    @Override
    public boolean is16KbPageDevice() {
        return binaryEngine.is16KbPageDevice();
    }

    @Override
    public String defaultDownloadUrl() {
        return binaryEngine.defaultDownloadUrl();
    }

    @Override
    public void download(ApkOptProgressCallback progress, ApkOptTaskControl control)
            throws Exception {
        final TransferControl transfer = new TransferControl();
        ApkOptDataSupport.checkpoint(transfer, control);
        try (TransferControlLink link = TransferControlLink.start(
                transfer, control == null ? null : control::isCancelled)) {
            binaryEngine.download(new ApkOptBinaryEnginePort.DownloadListener() {
                @Override
                public void onProgress(long done, long total) {
                    ApkOptDataSupport.checkpoint(transfer, control);
                    if (progress != null) progress.onProgress(done, total);
                }
            }, transfer);
            ApkOptDataSupport.checkpoint(transfer, control);
        }
    }
}
