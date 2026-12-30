package io.github.abdurazaaqmohammed.ui.apk.frida;

import android.app.Activity;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.api.FridaGadgetApi;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.CancellableHttp;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/**
 * Download and cache prompts for the Frida gadget engine. Hosts the engine
 * bundle offer, the frida-inject download, and the connectivity failure
 * feedback. Engine steps route through {@link FridaGadgetApi}; the dialogs
 * keep the behavior of the former engine-side prompts.
 */
public final class FridaGadgetBundleDialogs {

    private FridaGadgetBundleDialogs() {
    }

    /**
     * Makes sure the engine bundle is in the cache, offering to download it
     * (about 25 MB) when it is not. Safe to call from the UI thread.
     */
    public static void ensureBundle(Activity activity, Runnable onReady) {
        FridaGadgetApi api = ReGatewayHolder.gateway().fridaGadgetApi();
        if (api.isBundleReady(activity)) {
            onReady.run();
            return;
        }
        showDialog(BaseDialog.builder(activity)
                .setTitle(R.string.frida_download_required)
                .setMessage(activity.getString(R.string.frida_download_message, "~25"))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.download, (d, w) ->
                        downloadWithUi(activity, activity.getString(R.string.frida_downloading_engine),
                                api.bundleUrl(), new File(activity.getCacheDir(), "frida-gadget-bundle.zip"),
                                file -> {
                                    File dir = api.bundleDir(activity);
                                    dir.mkdirs();
                                    api.unzip(file, dir);
                                    file.delete();
                                    if (!api.isBundleReady(activity)) {
                                        throw new IOException("Engine bundle is missing expected files");
                                    }
                                })
                                .thenAccept(ready -> {
                                    if (ready) AppExecutors.runOnUiIfAlive(activity, onReady);
                                })
                                .exceptionally(e -> {
                                    showDownloadError(activity, e);
                                    return null;
                                })));
    }

    /**
     * Makes sure the frida-inject binary and the engine agent script are
     * cached for the Path C root tool.
     */
    public static void ensureInject(Activity activity, Runnable onReady) {
        FridaGadgetApi api = ReGatewayHolder.gateway().fridaGadgetApi();
        if (api.isInjectReady(activity)) {
            onReady.run();
            return;
        }
        ensureBundle(activity, () -> {
            String arch = api.fridaArchForAbi(PrivilegeManager.Native.deviceAbi());
            if (arch == null) arch = "android-arm64";
            String name = "frida-inject-" + api.fridaVersion() + "-" + arch + ".xz";
            String url = "https://github.com/frida/frida/releases/download/"
                    + api.fridaVersion() + "/" + name;
            downloadWithUi(activity, activity.getString(R.string.frida_downloading_inject),
                    url, new File(activity.getCacheDir(), name), file -> {
                        File dest = api.injectBinary(activity);
                        api.fridaDir(activity).mkdirs();
                        api.xzDecompress(file, dest);
                        file.delete();
                        PrivilegeManager.Native.setExecutableChecked(dest);
                        if (!dest.isFile() || dest.length() == 0) {
                            throw new IOException("frida-inject download failed");
                        }
                    })
                    .thenAccept(ready -> {
                        if (ready) AppExecutors.runOnUiIfAlive(activity, onReady);
                    })
                    .exceptionally(e -> {
                        showDownloadError(activity, e);
                        return null;
                    });
        });
    }

    /**
     * Unwraps {@link java.util.concurrent.CompletionException} and reports
     * plain connectivity failures with a readable message instead of the raw
     * {@code CompletionException: java.net.ConnectException: Failed to connect
     * to github.com/x.x.x.x:443} dump users keep sending in.
     */
    private static void showDownloadError(Activity activity, Throwable e) {
        Throwable cause = e;
        while (cause instanceof java.util.concurrent.CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        final Throwable failure = cause;
        AppExecutors.runOnUiIfAlive(activity, () -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            if (failure instanceof java.net.ConnectException || failure instanceof java.net.UnknownHostException
                    || failure instanceof java.net.SocketTimeoutException
                    || failure instanceof java.net.NoRouteToHostException
                    || failure instanceof java.net.SocketException) {
                String reason = failure.getLocalizedMessage() != null
                        ? failure.getLocalizedMessage() : failure.toString();
                showDialog(BaseDialog.builder(activity)
                        .setTitle(R.string.frida_download_required)
                        .setMessage(activity.getString(R.string.frida_download_failed, reason, "github.com"))
                        .setNegativeButton(android.R.string.cancel, null));
            } else {
                new ErrorUtil(activity).showError(failure);
            }
        });
    }

    /** Runs a download with a cancelable progress dialog; completes async. */
    private static CompletableFuture<Boolean> downloadWithUi(
            Activity activity, String title, String url, File tmp,
            ThrowingConsumer<File> onDownloaded) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        ProgressManager pm = new ProgressManager(activity, false);
        pm.setOperation(title)
                .setText(title)
                .setFile(tmp.getName())
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> taskFuture = AppExecutors.io().submit(() -> {
            try {
                CancellableHttp.downloadWithRetries(url, tmp, 3, pm.control(), pm::setBytes);
                pm.control().checkpoint();
                onDownloaded.accept(tmp);
                pm.onFinished();
                pm.dismiss();
                future.complete(true);
            } catch (Exception e) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                boolean cancelled = pm.isCancelling() || TransferCancelledException.isCancellation(e);
                pm.onFinished();
                pm.dismiss();
                if (cancelled) {
                    future.complete(false);
                } else {
                    future.completeExceptionally(e);
                }
            }
        });
        pm.onCancel(() -> future.complete(false));
        pm.bindFuture(taskFuture);
        return future;
    }

    /** Consumer of a downloaded file that may throw a checked exception. */
    public interface ThrowingConsumer<T> {
        void accept(T t) throws Exception;
    }

    private static AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        DialogUtil.applyAppFont(dialog);
        return dialog;
    }
}
