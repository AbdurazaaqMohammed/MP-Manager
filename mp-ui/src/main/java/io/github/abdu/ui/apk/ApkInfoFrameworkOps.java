package io.github.abdu.ui.apk;

import io.github.abdu.feature.apk.FrameworkExtractor;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.InterruptedIOException;
import java.util.concurrent.Future;

// ApkInfoDialogs framework download flow. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoFrameworkOps {

    /**
     * Downloads the pinned framework archive under a controllable progress
     * dialog, then runs {@code onDownloaded} back on the UI thread (the
     * decompile action). Cancelling the download just abandons the flow;
     * any other failure shows the framework download error and does not
     * proceed.
     */
    public static void downloadFrameworksThen(ApkInfoDialogs host, Runnable onDownloaded) {
        ProgressManager pm = new ProgressManager(host.context, false).setControllable(true).show();
        pm.setText(host.context.getString(R.string.framework_download_title));
        pm.setBytes(0, FrameworkExtractor.ZIP_SIZE);
        FrameworkExtractor.Progress progress = new FrameworkExtractor.Progress() {
            @Override
            public void update(long done, long total) {
                pm.setBytes(done, total);
            }

            @Override
            public void checkpoint() {
                pm.control().checkpoint();
            }
        };
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                FrameworkExtractor.downloadFrameworks(host.context, progress);
                AppExecutors.runOnUiIfAlive(host.context, onDownloaded);
            } catch (Exception e) {
                boolean cancelled = pm.isCancelling()
                        || e instanceof InterruptedIOException
                        || TransferCancelledException.isCancellation(e);
                if (cancelled) return;
                AppExecutors.runOnUiIfAlive(host.context, () -> DialogUtil.showStyled(BaseDialog.builder(host.context)
                        .setTitle(R.string.framework_download_title)
                        .setMessage(R.string.framework_download_failed)
                        .setPositiveButton(android.R.string.ok, null)));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }
}
