package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBinaryPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Delegates on-demand AAPT2 binary management to {@link Aapt2BinaryManager}. */
public final class ApkOptBinaryImpl implements ApkOptBinaryPort {
    private final Context context;

    public ApkOptBinaryImpl(Context context) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
    }

    @Override
    public boolean isReady() {
        return Aapt2BinaryManager.isReady(context);
    }

    @Override
    public boolean isDownloaded() {
        return Aapt2BinaryManager.isDownloaded(context);
    }

    @Override
    public File binary() {
        return Aapt2BinaryManager.binary(context);
    }

    @Override
    public long mainOffset() {
        return Aapt2BinaryManager.mainOffset(context);
    }

    @Override
    public String approximateSizeMb() {
        return Aapt2BinaryManager.approximateSizeMb();
    }

    @Override
    public boolean is16KbPageDevice() {
        return Aapt2BinaryManager.is16KbPageDevice();
    }

    @Override
    public String defaultDownloadUrl() {
        return Aapt2BinaryManager.DEFAULT_URL;
    }

    @Override
    public void download(ApkOptProgressCallback progress, ApkOptTaskControl control)
            throws Exception {
        final TransferControl transfer = new TransferControl();
        ApkOptDataSupport.checkpoint(transfer, control);
        try (io.github.abdurazaaqmohammed.util.io.TransferControlLink link =
                     io.github.abdurazaaqmohammed.util.io.TransferControlLink.start(
                             transfer, control == null ? null : control::isCancelled)) {
            Aapt2BinaryManager.download(context, new Aapt2BinaryManager.Progress() {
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
