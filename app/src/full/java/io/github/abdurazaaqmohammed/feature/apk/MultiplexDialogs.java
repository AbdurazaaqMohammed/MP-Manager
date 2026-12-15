package io.github.abdurazaaqmohammed.feature.apk;

import android.text.TextUtils;
import android.text.format.Formatter;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import com.android.apksig.ApkSigner;

import java.io.File;
import java.security.cert.X509Certificate;
import java.util.Locale;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;
import top.nkbe.nza.sign.GenericSignatureKey;
import top.nkbe.nza.sign.V2V3SchemeSigner;

/**
 * Full-flavor APK data multiplexing flow: detects the stored embedded APK,
 * redirects identical entries (ApkDataMultiplexer), then signs with the raw
 * NeoApk V2/V3 signer — the only signing that preserves the layout.
 */
final class MultiplexDialogs {

    private MultiplexDialogs() {
    }

    static void show(MainActivity context, DialogUtil dialogUtil, boolean pane1,
                     File file, String fileName) {
        new Thread(() -> {
            String hostEntry;
            try {
                hostEntry = ApkDataMultiplexer.detectHostEntry(file);
            } catch (Exception e) {
                hostEntry = null;
            }
            final String detected = hostEntry;
            context.handler.post(() -> {
                if (TextUtils.isEmpty(detected)) {
                    Extensions.showMessage(context, context.getString(R.string.multiplex_no_host));
                    return;
                }
                boolean autosign = PreferenceManager.getDefaultSharedPreferences(context)
                        .getBoolean("autosign", true);
                TextView info = new TextView(context);
                info.setText(context.getString(R.string.multiplex_info, detected));
                info.setTextSize(14);
                int pad = (int) (16 * context.getResources().getDisplayMetrics().density);
                info.setPadding(pad, pad, pad, 0);
                dialogUtil.getDialogBuilder()
                        .setTitle(context.getString(R.string.multiplex_title, fileName))
                        .setView(info)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.multiplex_run, (d, w) -> {
                            if (autosign) {
                                SignWrapper.requireAuth(context, sw -> run(context, pane1, file, fileName, detected, sw));
                            } else {
                                run(context, pane1, file, fileName, detected, null);
                            }
                        })
                        .show();
            });
        }, "MultiplexDetect").start();
    }

    private static void run(MainActivity context, boolean pane1, File file, String fileName,
                            String hostEntry, SignWrapper sw) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.multiplex_run)
                .setFile(file.getName())
                .setText(context.getString(R.string.multiplex_run))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(true)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File out = uniqueOutput(file);
            try {
                long saved = ApkDataMultiplexer.multiplex(file, out, hostEntry, pm);
                pm.control().checkpoint();
                if (sw != null) {
                    pm.setText(context.getString(R.string.signing, out.getName()));
                    ApkSigner.SignerConfig cfg = sw.signerConfig();
                    V2V3SchemeSigner.sign(out, new GenericSignatureKey(
                            cfg.getPrivateKey(), cfg.getCertificates().toArray(new X509Certificate[0])), true, true);
                }
                AppExecutors.runOnUiIfAlive(context, () -> {
                    Extensions.showMessage(context, context.getString(R.string.multiplex_done,
                            out.getName(), Formatter.formatFileSize(context, Math.max(saved, 0))));
                    context.loadFolderInPane(file.getParentFile(), pane1, false);
                });
            } catch (OutOfMemoryError oom) {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                System.gc();
                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(
                        new OutOfMemoryError(context.getString(R.string.out_of_memory_operation))));
            } catch (Throwable t) {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                if (TransferCancelledException.isCancellation(t) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () ->
                            Extensions.showMessage(context, context.getString(R.string.cancelled)));
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(t));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static File uniqueOutput(File input) {
        String base = input.getName();
        if (base.toLowerCase(Locale.ROOT).endsWith(".apk")) {
            base = base.substring(0, base.length() - 4);
        }
        File out = new File(input.getParentFile(), base + "-multiplexed.apk");
        int i = 1;
        while (out.exists()) {
            out = new File(input.getParentFile(), base + "_" + (++i) + "-multiplexed.apk");
        }
        return out;
    }
}
