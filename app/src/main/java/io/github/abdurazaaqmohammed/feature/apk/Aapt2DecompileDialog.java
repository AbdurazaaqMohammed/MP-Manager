package io.github.abdurazaaqmohammed.feature.apk;

import android.app.Activity;

import androidx.appcompat.app.AlertDialog;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2DecompilePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBinaryPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDecompileResult;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/**
 * AAPT2 resource decompile entry: ensures the on-demand AAPT2 binary (same
 * download prompt as resource optimization), then decodes the APK's binary
 * XML/resources into a sibling folder. Output is text dumps, so no signing.
 */
public final class Aapt2DecompileDialog {
    private Aapt2DecompileDialog() {
    }

    static void show(MainActivity activity, File input) {
        ensureBinaryThen(activity, () -> start(activity, input));
    }

    /** Runs {@code onReady} now when the binary is present, else after the download prompt. */
    public static void ensureBinaryThen(MainActivity activity, Runnable onReady) {
        ApkOptBinaryPort binary = ServiceLocator.get().apkOptAapt2Binary();
        if (binary.isReady()) {
            onReady.run();
            return;
        }
        AlertDialog installDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.aapt2_install_title)
                .setMessage(activity.getString(R.string.aapt2_install_message,
                        binary.approximateSizeMb()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.download, (d, w) -> downloadAndStart(activity, onReady)));
        applyChrome(installDialog);
    }

    private static void downloadAndStart(MainActivity activity, Runnable onReady) {
        ProgressManager progress = new ProgressManager(activity, false)
                .setOperation(R.string.aapt2_install_title)
                .setText(activity.getString(R.string.aapt2_installing))
                .setProgress(0, 1000)
                .setCancellable(true)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                ServiceLocator.get().apkOptAapt2Binary().download((done, total) -> activity.handler.post(() -> {
                    if (total > 0) progress.setProgress((int) Math.min(1000, done * 1000 / total), 1000);
                }), progress::isCancelling);
                activity.handler.post(() -> {
                    feedback(activity, activity.getString(R.string.aapt2_install_done));
                    onReady.run();
                });
            } catch (TransferCancelledException e) {
                activity.handler.post(() -> feedback(activity, activity.getString(R.string.cancelled)));
            } catch (Throwable e) {
                if (TransferCancelledException.isCancellation(e) || progress.isCancelling()) {
                    activity.handler.post(() -> feedback(activity, activity.getString(R.string.cancelled)));
                    return;
                }
                activity.handler.post(() -> {
                    AlertDialog failed = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.aapt2_install_title)
                            .setMessage(activity.getString(R.string.aapt2_install_failed,
                                    Exceptions.briefMessage(e)))
                            .setPositiveButton(android.R.string.ok, null));
                    applyChrome(failed);
                });
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
        });
        progress.bindFuture(future);
    }

    private static void start(MainActivity activity, File input) {
        ProgressManager progress = new ProgressManager(activity, true)
                .setOperation(R.string.decompile_aapt2_resources)
                .setText(activity.getString(R.string.decompile_aapt2_resources))
                .setControllable(true)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                APKLogger logger = progress.getLogger();
                ApkOptAapt2DecompilePort decompilePort = ServiceLocator.get().apkOptAapt2Decompile();
                ApkOptDecompileResult result = decompilePort.decompileResources(
                        input, logger::logMessage, null, progress::isCancelling);
                activity.handler.post(() -> {
                    feedback(activity, activity.getString(R.string.aapt2_decompile_done,
                            result.getDir().getName(), result.getXmlFiles()));
                    activity.refreshAllPanes();
                });
            } catch (TransferCancelledException e) {
                activity.handler.post(() -> feedback(activity, activity.getString(R.string.cancelled)));
            } catch (Throwable e) {
                if (TransferCancelledException.isCancellation(e) || progress.isCancelling()) {
                    activity.handler.post(() -> feedback(activity, activity.getString(R.string.cancelled)));
                    return;
                }
                activity.handler.post(() -> new ErrorUtil(activity).showError(e));
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
        });
        progress.bindFuture(future);
    }

    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }
}
