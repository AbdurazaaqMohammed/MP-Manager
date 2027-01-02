package io.github.abdu.re.apk;

import io.github.abdu.re.api.ApkSignatureDialogPort;
import io.github.abdu.re.api.ReHost;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.re.api.SignWrapper;
import io.github.abdu.re.apk.SignatureStripUtil;

import android.graphics.Typeface;
import android.widget.ScrollView;
import android.widget.TextView;

import com.android.apksig.ApkVerifier;
import com.reandroid.apk.APKLogger;

import io.github.abdu.domain.re.ApkSignToolsTexts;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import io.github.abdurazaaqmohammed.utils.CertUtil;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import io.github.abdurazaaqmohammed.utils.CertUtil;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.ProgressPort;
import io.github.abdu.util.io.ProgressPorts;
import io.github.abdu.util.io.TransferCancelledException;

import java.io.File;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import io.github.abdurazaaqmohammed.utils.CertUtil;

/**
 * APK signature workflows: kill verification, strip, health report,
 * certificate viewer, batch signing. Extracted from ApkToolsHandler.
 */
public class ApkSignatureTools implements io.github.abdu.re.api.ApkSignatureDialogsApi {

    private final ReHost context;
    private final ApkSignatureDialogPort dialogPort;
    private final boolean pane1;

    public ApkSignatureTools(ReHost context, ApkSignatureDialogPort dialogPort, boolean pane1) {
        this.context = context;
        this.dialogPort = dialogPort;
        this.pane1 = pane1;
    }

    /** Dialog texts; the composition root binds them via {@link #setTexts}. */
    private static volatile Supplier<ApkSignToolsTexts> texts =
            () -> { throw new IllegalStateException("ApkSignToolsTexts not bound"); };

    /** Binds the signature texts at the composition root. */
    public static void setTexts(Supplier<ApkSignToolsTexts> supplier) { texts = supplier; }

    private void feedback(CharSequence message) {
        if (context == null) return;
        android.app.Activity activity = (android.app.Activity) context.context();
        if (activity.isFinishing() || activity.isDestroyed()) return;
        dialogPort.showSignFeedback(context, message);
    }


    public void showCertificateDialog(File apkFile) {
        dialogPort.showSignatureInfo(context, apkFile);
    }

    public void batchSignApks(List<File> apks) {
        SignWrapper.requireAuth((androidx.appcompat.app.AppCompatActivity) context.context(), sw -> {
            ProgressPort pm = ProgressPorts.create((android.app.Activity) context.context(), false)
                    .setOperation(texts.get().signingCard())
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
                        String msg = String.format(texts.get().signing(), apk.getName());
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
                                feedback(String.format(texts.get().signed(), signedCount + " APKs"));
                                context.refreshAllPanes();
                            } else {
                                feedback(texts.get().opCancelled());
                            }
                            return;
                        }
                        feedback(String.format(texts.get().signed(), total + " APKs"));
                        context.refreshAllPanes();
                    });
                } catch (TransferCancelledException e) {
                    context.uiHandler().post(() -> feedback(texts.get().cancelled()));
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
        ProgressPort pm = ProgressPorts.create((android.app.Activity) context.context(), false)
                .setOperation(texts.get().signature())
                .setText(texts.get().loading())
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
                    feedback(done ? texts.get().signatureRemoved() : texts.get().failedToRemoveSignature());
                    if (done) context.refreshAllPanes();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    context.uiHandler().post(() -> feedback(texts.get().cancelled()));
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
        ProgressPort pm = ProgressPorts.create((android.app.Activity) context.context(), true)
                .setOperation(texts.get().signatureHealth())
                .setText(texts.get().loading())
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
                    dialogPort.showStyledDialog(dialogPort.getDialogBuilder()
                            .setTitle(texts.get().signatureHealth())
                            .setView(scroll)
                            .setNegativeButton(android.R.string.ok, null)
                            .setNeutralButton(texts.get().reSign(), (d, w) -> dialogPort.showSignatureKeyDialog(context, apk, false))
                            .setPositiveButton(texts.get().fixAlignment(), (d, w) -> {
                                ProgressPort pm2 = ProgressPorts.create((android.app.Activity) context.context(), false)
                                        .setOperation(texts.get().fixAlignment())
                                        .setText(texts.get().loading())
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
                                                feedback(texts.get().sigAlignedResignRequired());
                                                dialogPort.showSignatureKeyDialog(context, apk, false);
                                            } else {
                                                showSignatureHealthDialog(apk);
                                            }
                                        });
                                    } catch (Exception e) {
                                        if (TransferCancelledException.isCancellation(e) || pm2.isCancelling()) {
                                            context.uiHandler().post(() -> feedback(texts.get().cancelled()));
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
                            }));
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
