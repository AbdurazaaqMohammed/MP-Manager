package io.github.abdurazaaqmohammed.re.apk;

import io.github.abdurazaaqmohammed.re.apk.SignatureInfoDialog;

import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.re.apk.SignatureStripUtil;

import android.graphics.Typeface;
import android.widget.ScrollView;
import android.widget.TextView;

import com.android.apksig.ApkVerifier;
import com.reandroid.apk.APKLogger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import io.github.abdurazaaqmohammed.utils.CertUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

import java.io.File;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * APK signature workflows: kill verification, strip, health report,
 * certificate viewer, batch signing. Extracted from ApkToolsHandler.
 */
public class ApkSignatureTools implements io.github.abdurazaaqmohammed.re.api.ApkSignatureDialogsApi {

    private final ReHost context;
    private final DialogUtil dialogUtil;
    private final UIHelper uiHelper;
    private final boolean pane1;

    public ApkSignatureTools(ReHost context, DialogUtil dialogUtil, UIHelper uiHelper, boolean pane1) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.uiHelper = uiHelper;
        this.pane1 = pane1;
    }

    private void feedback(CharSequence message) {
        if (context == null) return;
        android.app.Activity activity = (android.app.Activity) context.context();
        if (activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(context.context().getString(resId));
    }


    public void showCertificateDialog(File apkFile) {
        SignatureInfoDialog.show((androidx.appcompat.app.AppCompatActivity) context.context(), dialogUtil, apkFile);
    }

    public void batchSignApks(List<File> apks) {
        SignWrapper.requireAuth((androidx.appcompat.app.AppCompatActivity) context.context(), sw -> {
            ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                    .setOperation(R.string.signing_card)
                    .setCancellable(true)
                    .setHideable(false)
                    .show();
            sw.setControl(pm.control());
            int total = apks.size();
            int denom = Math.max(1, total);
            pm.setProgress(0, 100);
            pm.setItems(0, total);
            APKLogger logger = pm.getLogger();
            Future<?> future = AppExecutors.io().submit(() -> {
                List<File> signed = new ArrayList<>();
                try {
                    for (int i = 0; i < total; i++) {
                        pm.control().checkpoint();
                        if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                        File apk = apks.get(i);
                        String msg = context.rss().getString(R.string.signing, apk.getName());
                        pm.setFile(apk.getName());
                        pm.setText(msg);
                        logger.logMessage(msg);
                        int startPct = (i * 100) / denom;
                        int endPct = ((i + 1) * 100) / denom;
                        File out = signedOutputFor(apk);
                        try {
                            sw.signApk(apk, out, pm, startPct, endPct);
                        } catch (Exception ex) {
                            if (TransferCancelledException.isCancellation(ex) || pm.isCancelling()) {
                                if (out.exists()) //noinspection ResultOfMethodCallIgnored
                                    out.delete();
                                break;
                            }
                            throw ex;
                        }
                        signed.add(out);
                        pm.setProgress(endPct, 100);
                        pm.setItems(i + 1, total);
                    }
                    int signedCount = signed.size();
                    boolean cancelled = pm.isCancelling() || Thread.currentThread().isInterrupted();
                    context.uiHandler().post(() -> {
                        if (cancelled) {
                            if (signedCount > 0) {
                                feedback(context.rss().getString(R.string.signed, signedCount + " APKs"));
                                context.refreshAllPanes();
                            } else {
                                feedback(context.rss().getString(R.string.op_cancelled));
                            }
                            return;
                        }
                        feedback(context.rss().getString(R.string.signed, total + " APKs"));
                        context.refreshAllPanes();
                    });
                } catch (TransferCancelledException e) {
                    context.uiHandler().post(() -> feedback(R.string.cancelled));
                } catch (Exception e) {
                    AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> new ErrorUtil((android.app.Activity) context.context()).showError(e));
                } finally {
                    logger.close();
                    pm.onFinished();
                    pm.dismiss();
                }
            });
            pm.bindFuture(future);
        });
    }

    private static File signedOutputFor(File apk) {
        String name = apk.getName();
        File sibling = new File(apk.getParentFile(),
                name.replaceFirst("\\.(xapk|aspk|apk[sm]|apk)$", "_signed.$1"));
        if (sibling.equals(apk)) sibling = new File(apk.getParentFile(), name + "_signed");
        return FileUtils.getUnusedFile(sibling);
    }

    public void removeSignature(File apk) {
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                .setOperation(R.string.signature)
                .setText(context.rss().getString(R.string.loading))
                .setProgress(0, 3)
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File stageDir = new File(context.context().getCacheDir(), "strip_sig_" + System.nanoTime());
            try {
                pm.control().checkpoint();
                if (!stageDir.isDirectory() && !stageDir.mkdirs()) {
                    throw new java.io.IOException("Cannot create temp workspace");
                }
                File tempApk = new File(stageDir, apk.getName());
                FileUtils.copyFile(apk, tempApk);
                pm.setProgress(1, 3);
                pm.control().checkpoint();
                boolean ok = SignatureStripUtil.strip(tempApk);
                boolean stillSigned = ok && SignatureStripUtil.hasSignature(tempApk);
                boolean done = ok && !stillSigned;
                pm.setProgress(2, 3);
                pm.control().checkpoint();
                if (done) {
                    File bak = new File(apk.getParentFile(), apk.getName() + ".bak");
                    if (!bak.exists()) FileUtils.backupCopy(apk, bak);
                    FileUtils.copyFile(tempApk, apk);
                }
                pm.setProgress(3, 3);
                context.uiHandler().post(() -> {
                    feedback(context.rss().getString(done ? R.string.signature_removed : R.string.failed_to_remove_signature));
                    if (done) context.refreshAllPanes();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    context.uiHandler().post(() -> feedback(R.string.cancelled));
                    return;
                }
                context.uiHandler().post(() -> new ErrorUtil((android.app.Activity) context.context()).showError(e));
            } finally {
                com.reandroid.apkeditor.Util.deleteDir(stageDir);
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    @Override
    public void showSignatureHealthDialog(File apk) {
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), true)
                .setOperation(R.string.signature_health)
                .setText(context.rss().getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                String report = buildSignatureHealthReport(apk);
                context.uiHandler().post(() -> {
                    if (pm.isCancelling() || ((android.app.Activity) context.context()).isFinishing() || ((android.app.Activity) context.context()).isDestroyed()) return;
                    TextView tv = new TextView(context.context());
                    tv.setText(report);
                    tv.setTextIsSelectable(true);
                    tv.setTextSize(13);
                    tv.setTypeface(Typeface.MONOSPACE);
                    int pad = dp(16);
                    tv.setPadding(pad, pad, pad, pad);
                    ScrollView scroll = new ScrollView(context.context());
                    scroll.addView(tv);
                    dialogUtil.styleAlertDialog(dialogUtil.getDialogBuilder()
                            .setTitle(R.string.signature_health)
                            .setView(scroll)
                            .setNegativeButton(android.R.string.ok, null)
                            .setNeutralButton(R.string.re_sign, (d, w) -> SignatureKeyDialog.show((androidx.appcompat.app.AppCompatActivity) context.context(), apk, false))
                            .setPositiveButton(R.string.fix_alignment, (d, w) -> {
                                ProgressManager pm2 = new ProgressManager((android.app.Activity) context.context(), false)
                                        .setOperation(R.string.fix_alignment)
                                        .setText(context.rss().getString(R.string.loading))
                                        .setProgress(0, 2)
                                        .setCancellable(true)
                                        .setHideable(false)
                                        .show();
                                Future<?> alignFuture = AppExecutors.io().submit(() -> {
                                    File stageDir = new File(context.context().getCacheDir(), "align_apk_" + System.nanoTime());
                                    try {
                                        pm2.control().checkpoint();
                                        if (!stageDir.isDirectory() && !stageDir.mkdirs()) {
                                            throw new java.io.IOException("Cannot create temp workspace");
                                        }
                                        File tempApk = new File(stageDir, apk.getName());
                                        FileUtils.copyFile(apk, tempApk);
                                        pm2.setProgress(1, 2);
                                        pm2.control().checkpoint();
                                        boolean hadSig = SignatureStripUtil.hasSignature(tempApk);
                                        boolean changed = ApkZipAlignUtil.ensureInstallable(tempApk);
                                        pm2.control().checkpoint();
                                        if (changed) {
                                            FileUtils.copyFile(tempApk, apk);
                                        }
                                        pm2.setProgress(2, 2);
                                        context.uiHandler().post(() -> {
                                            if (changed && hadSig) {
                                                feedback(context.rss().getString(R.string.sig_aligned_resign_required));
                                                SignatureKeyDialog.show((androidx.appcompat.app.AppCompatActivity) context.context(), apk, false);
                                            } else {
                                                showSignatureHealthDialog(apk);
                                            }
                                        });
                                    } catch (Exception e) {
                                        if (TransferCancelledException.isCancellation(e) || pm2.isCancelling()) {
                                            context.uiHandler().post(() -> feedback(R.string.cancelled));
                                            return;
                                        }
                                        context.uiHandler().post(() -> new ErrorUtil((android.app.Activity) context.context()).showError(e));
                                    } finally {
                                        com.reandroid.apkeditor.Util.deleteDir(stageDir);
                                        pm2.onFinished();
                                        pm2.dismiss();
                                    }
                                });
                                pm2.bindFuture(alignFuture);
                            })
                            .show());
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private String buildSignatureHealthReport(File apk) {
        StringBuilder sb = new StringBuilder();
        String issue = ApkZipAlignUtil.installIssue(apk);
        sb.append("Zipalign: ").append(issue == null ? "OK" : issue).append('\n');
        ApkVerifier.Result result = null;
        String verifyError = null;
        try {
            result = new ApkVerifier.Builder(apk).build().verify();
        } catch (Exception e) {
            verifyError = Exceptions.briefMessage(e);
        }
        String v1;
        String v2;
        String v3;
        String v4;
        if (verifyError != null) {
            v1 = "error: " + verifyError;
            v2 = "error: " + verifyError;
            v3 = "error: " + verifyError;
            v4 = "error: " + verifyError;
        } else {
            try {
                v1 = result.isVerifiedUsingV1Scheme() ? "verified" : "missing or invalid";
            } catch (Exception e) {
                v1 = "error: " + e.getMessage();
            }
            try {
                v2 = result.isVerifiedUsingV2Scheme() ? "verified" : "missing or invalid";
            } catch (Exception e) {
                v2 = "error: " + e.getMessage();
            }
            try {
                boolean v3Ok = result.isVerifiedUsingV3Scheme() || result.isVerifiedUsingV31Scheme();
                v3 = v3Ok ? "verified" : "missing or invalid";
            } catch (Exception e) {
                v3 = "error: " + e.getMessage();
            }
            try {
                v4 = result.isVerifiedUsingV4Scheme() ? "verified" : "not present";
            } catch (Exception e) {
                v4 = "error: " + e.getMessage();
            }
        }
        sb.append("V1 (JAR): ").append(v1).append('\n');
        sb.append("V2 (APK Signature Scheme v2): ").append(v2).append('\n');
        sb.append("V3 / V3.1 (APK Signature Scheme v3): ").append(v3).append('\n');
        sb.append("V4 (Streaming): ").append(v4).append('\n');
        String sha256 = "none";
        try {
            List<X509Certificate> certs = CertUtil.getCertificatesUnverified(apk);
            if (certs == null || certs.isEmpty()) certs = CertUtil.getCertificates(apk);
            if (certs != null && !certs.isEmpty()) sha256 = CertUtil.getSha256(certs.get(0));
        } catch (Exception e) {
            sha256 = "error: " + (Exceptions.briefMessage(e));
        }
        sb.append("Cert SHA-256: ").append(sha256);
        return sb.toString();
    }

    private int dp(int dp) {
        return (int) (dp * context.context().getResources().getDisplayMetrics().density + 0.5f);
    }
}
