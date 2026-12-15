package io.github.abdurazaaqmohammed.re.apk;

import io.github.abdurazaaqmohammed.re.apk.JiaguDumpDialog;
import io.github.abdurazaaqmohammed.re.apk.JiaguDumpEngine;
import io.github.abdurazaaqmohammed.re.apk.JiaguUnpackEngine;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;

import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * APK menu entry for the offline Jiagu unpacker: rebuilds an installable APK
 * from the original file plus the DEX dump produced by the root Jiagu Dumper tool.
 */
public final class JiaguUnpackDialog {

    private JiaguUnpackDialog() {}

    private static AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        applyDialogChrome(dialog);
        return dialog;
    }

    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    public static void show(MainActivity context, File file) {
        AppExecutors.io().execute(() -> {
            String pkg = null;
            boolean jiagu;
            try {
                jiagu = JiaguUnpackEngine.isJiagu(file);
                JiaguUnpackEngine.ManifestData md = JiaguUnpackEngine.decodeManifest(file);
                pkg = md.entries != null ? JiaguUnpackEngine.manifestAttr(md.entries, "package") : null;
            } catch (Exception e) {
                new ErrorUtil(context).showError(e);
                return;
            }
            if (!jiagu) {
                context.handler.post(() -> showDialog(BaseDialog.builder(context)
                        .setTitle(R.string.jiagu_unpack)
                        .setMessage(R.string.jiagu_not_protected)
                        .setPositiveButton(android.R.string.ok, null)));
                return;
            }
            String packageName = pkg;
            File dump = JiaguDumpEngine.latestDump(context, packageName);
            if (dump == null) {
                context.handler.post(() -> showDialog(BaseDialog.builder(context)
                        .setTitle(R.string.jiagu_unpack)
                        .setMessage(context.getString(R.string.jiagu_no_dump, packageName))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.jiagu_open_dumper, (d, w) ->
                                JiaguDumpDialog.show(context, packageName))));
                return;
            }
            List<File> dexes = new ArrayList<>();
            File[] children = dump.listFiles();
            if (children != null) {
                for (File c : children) {
                    if (c.isFile() && c.getName().endsWith(".dex")) dexes.add(c);
                }
            }
            if (dexes.isEmpty()) {
                context.handler.post(() -> showDialog(BaseDialog.builder(context)
                        .setTitle(R.string.jiagu_unpack)
                        .setMessage(context.getString(R.string.jiagu_no_dump, packageName))
                        .setPositiveButton(android.R.string.ok, null)));
                return;
            }
            int dexCount = dexes.size();
            String dumpPath = dump.getAbsolutePath();
            boolean autosign = PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean("autosign", true);
            context.handler.post(() -> showDialog(BaseDialog.builder(context)
                    .setTitle(R.string.jiagu_unpack)
                    .setMessage(context.getString(R.string.jiagu_unpack_confirm, dexCount, dumpPath))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.jiagu_unpack, (d, w) ->
                            run(context, file, dexes, autosign))));
        });
    }

    private static void run(MainActivity context, File file, List<File> dexes, boolean autosign) {
        ProgressManager pm = new ProgressManager(context, false)
                .setCancellable(true)
                .setHideable(true)
                .setProgress(0, 100)
                .setOperation(context.getString(R.string.jiagu_unpack))
                .setFile(file.getName())
                .show();
        APKLogger logger = pm.getLogger();
        Future<?> future = AppExecutors.io().submit(() -> {
            JiaguUnpackEngine.Result result = null;
            try {
                pm.control().checkpoint();
                pm.setProgress(15, 100);
                result = JiaguUnpackEngine.unpack(context, file, dexes, logger);
                pm.control().checkpoint();
                pm.setProgress(90, 100);
                for (String line : result.log) logger.logMessage(line);
                pm.setProgress(100, 100);
                try {
                    logger.close();
                } catch (Exception ignored) {
                }
                pm.onFinished();
                pm.dismiss();
                final File unpackedApk = result.apk;
                if (autosign) {
                    context.handler.post(() -> SignWrapper.requireAuth(context, wrapper -> {
                        ProgressManager signPm = new ProgressManager(context, false)
                                .setCancellable(true)
                                .setProgress(0, 100)
                                .setOperation(context.getString(R.string.signing_card))
                                .setFile(unpackedApk.getName())
                                .setText(context.getString(R.string.signing, unpackedApk.getName()))
                                .show();
                        Future<?> signFuture = AppExecutors.io().submit(() -> {
                            try {
                                wrapper.signApk(unpackedApk, signPm);
                                context.handler.post(() -> {
                                    try {
                                        context.refreshAllPanes();
                                    } catch (Exception ignored) {
                                    }
                                });
                            } catch (Exception e) {
                                if (TransferCancelledException.isCancellation(e) || signPm.isCancelling()) {
                                    AppExecutors.runOnUiIfAlive(context, () -> MpFeedback.show(
                                            context, context.getString(R.string.cancelled), context.findViewById(R.id.bottomBar)));
                                    return;
                                }
                                new ErrorUtil(context).showError(e);
                            } finally {
                                signPm.onFinished();
                                signPm.dismiss();
                            }
                        });
                        signPm.bindFuture(signFuture);
                    }));
                } else {
                    context.handler.post(() -> {
                        try {
                            context.refreshAllPanes();
                        } catch (Exception ignored) {
                        }
                    });
                }
            } catch (OutOfMemoryError oom) {
                if (result != null && result.apk != null) //noinspection ResultOfMethodCallIgnored
                    result.apk.delete();
                System.gc();
                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(
                        new OutOfMemoryError(context.getString(R.string.out_of_memory_operation))));
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    if (result != null && result.apk != null) //noinspection ResultOfMethodCallIgnored
                        result.apk.delete();
                    AppExecutors.runOnUiIfAlive(context, () -> MpFeedback.show(
                            context, context.getString(R.string.cancelled), context.findViewById(R.id.bottomBar)));
                    return;
                }
                new ErrorUtil(context).showError(e);
            } finally {
                try {
                    logger.close();
                } catch (Exception ignored) {
                }
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }
}
