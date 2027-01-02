// APKExtractorActivity APK share. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkExtract;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.apk.extract.ApkExtractPort;
import io.github.abdu.domain.apk.extract.ApkSigningConfig;
import io.github.abdu.domain.apk.extract.OperationProgress;
import io.github.abdu.domain.apk.extract.PackageDetails;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import androidx.core.content.FileProvider;
import android.content.Intent;
import android.net.Uri;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Future;

public final class APKExtractorShareOps {
    static void share(APKExtractorActivity host, boolean antisplit, List<Integer> itemsToProcess) {
        // Authenticate before merging when the result will be autosigned.
        boolean willSign = antisplit && host.signApk
                && UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences").getBoolean("autosign", true);
        if (willSign) {
            boolean anySplit = false;
            try {
                for (int i : itemsToProcess) {
                    if (APKExtractorAdapterOps.getCurrentAdapter(host).filteredAppInfoList.get(i).isSplit) { anySplit = true; break; }
                }
            } catch (Exception ignored) {
            }
            willSign = anySplit;
        }
        if (willSign) {
            APKExtractorSigningAuthOps.requireSigningAuth(host, cfg -> startShare(host, antisplit, itemsToProcess, cfg));
        } else {
            startShare(host, antisplit, itemsToProcess, null);
        }
    }

    static void startShare(APKExtractorActivity host, boolean antisplit, List<Integer> itemsToProcess, ApkSigningConfig preAuth) {
        ProgressManager pm = new ProgressManager(host, false)
                .setOperation(R.string.share_apk)
                .setText(host.getString(R.string.loading))
                .setControllable(true)
                .setHideable(true)
                .show();
        int totalItems = itemsToProcess.size();
        pm.setProgress(0, Math.max(1, totalItems));
        pm.setItems(0, totalItems);
        ArrayList<Uri> fileUris = new ArrayList<>();
        ArrayList<File> mergedFiles = new ArrayList<>();

        Future<?> shareFuture = AppExecutors.io().submit(() -> {
            String authority = "io.github.abdurazaaqmohammed.MPManager.provider";
            ApkExtractPort extract = UiPortsApkExtract.apkExtractOperations();
            OperationProgress shareProgress = APKExtractorExtractOps.operationProgress(host, pm, false);
            try {
                for (int idx = 0; idx < totalItems; idx++) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    int i = itemsToProcess.get(idx);
                    try {
                        PackageDetails ai = APKExtractorAdapterOps.getCurrentAdapter(host).filteredAppInfoList.get(i);
                        pm.setText(ai.name);
                        boolean split = ai.isSplit;
                        List<File> shareFiles = extract.collectShareFiles(
                                new File(ai.filePath), split, antisplit, shareProgress);
                        for (File f : shareFiles) {
                            if (f == null) continue;
                            if (split && antisplit) {
                                if (pm.isCancelling()) {
                                    f.delete();
                                    break;
                                }
                                fileUris.add(FileProvider.getUriForFile(host, authority, f));
                                mergedFiles.add(f);
                            } else {
                                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                                fileUris.add(FileProvider.getUriForFile(host, authority, f));
                            }
                        }
                        if (pm.isCancelling()) break;
                    } catch (TransferCancelledException ignored) {
                        break;
                    } catch (Exception e) {
                        if (TransferCancelledException.isCancellation(e)) break;
                        new ErrorUtil(host).showError(e);
                    }
                    pm.setProgress(idx + 1, Math.max(1, totalItems));
                    pm.setItems(idx + 1, totalItems);
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }

            if (pm.isCancelling() || fileUris.isEmpty()) {
                if (pm.isCancelling()) AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                return;
            }
            if (!mergedFiles.isEmpty() && host.signApk && UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences").getBoolean("autosign", true)) {
                final List<File> toSign = new ArrayList<>(mergedFiles);
                if (preAuth != null) {
                    AppExecutors.runOnUiIfAlive(host, () -> APKExtractorExtractOps.signFilesThen(host, toSign, preAuth,
                            () -> fireMultipleShareIntent(host, fileUris)));
                } else {
                    AppExecutors.runOnUiIfAlive(host, () -> APKExtractorSigningAuthOps.requireSigningAuth(host,
                            cfg -> APKExtractorExtractOps.signFilesThen(host, toSign, cfg, () -> fireMultipleShareIntent(host, fileUris))));
                }
            } else {
                AppExecutors.runOnUiIfAlive(host, () -> fireMultipleShareIntent(host, fileUris));
            }
        });
        pm.bindFuture(shareFuture);
    }

    static void fireMultipleShareIntent(APKExtractorActivity host, ArrayList<Uri> fileUris) {
        Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType("application/vnd.android.package-archive")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, fileUris)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        host.startActivity(Intent.createChooser(intent, host.rss.getString(R.string.share_apk)));
    }

    public static void share(APKExtractorActivity host, int pos, boolean antisplit) {
        // Authenticate before merging when the result will be autosigned.
        boolean willSign = false;
        if (antisplit && host.signApk
                && UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences").getBoolean("autosign", true)) {
            try {
                willSign = APKExtractorAdapterOps.getCurrentAdapter(host).filteredAppInfoList.get(pos).isSplit;
            } catch (Exception ignored) {
            }
        }
        if (willSign) {
            APKExtractorSigningAuthOps.requireSigningAuth(host, cfg -> startShare(host, pos, antisplit, cfg));
        } else {
            startShare(host, pos, antisplit, null);
        }
    }

    static void startShare(APKExtractorActivity host, int pos, boolean antisplit, ApkSigningConfig preAuth) {
        ProgressManager pm = new ProgressManager(host, true)
                .setOperation(R.string.share_apk)
                .setText(host.getString(R.string.loading))
                .setControllable(true)
                .setHideable(true)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            ArrayList<Uri> fileUris = new ArrayList<>();
            boolean isMultiple = false;
            final File[] toShare = new File[1];
            boolean split = false;
            try {
                PackageDetails ai = APKExtractorAdapterOps.getCurrentAdapter(host).filteredAppInfoList.get(pos);
                split = ai.isSplit;
                ApkExtractPort extract = UiPortsApkExtract.apkExtractOperations();
                List<File> shareFiles = extract.collectShareFiles(new File(ai.filePath), split,
                        antisplit, APKExtractorExtractOps.operationProgress(host, pm, false));
                String authority = "io.github.abdurazaaqmohammed.MPManager.provider";

                if (split && antisplit) {
                    if (!shareFiles.isEmpty()) toShare[0] = shareFiles.get(0);
                } else if (split) {
                    for (File f : shareFiles) {
                        if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                        fileUris.add(FileProvider.getUriForFile(host, authority, f));
                    }
                    if (fileUris.size() > 1) {
                        isMultiple = true;
                    } else {
                        toShare[0] = new File(ai.filePath);
                    }
                } else {
                    toShare[0] = new File(ai.filePath);
                }
            } catch (TransferCancelledException ignored) {
                if (split && antisplit && toShare[0] != null) toShare[0].delete();
                return;
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    if (split && antisplit && toShare[0] != null) toShare[0].delete();
                    return;
                }
                new ErrorUtil(host).showError(e);
                return;
            } finally {
                pm.onFinished();
                pm.dismiss();
            }

            if (pm.isCancelling()) {
                if (split && antisplit && toShare[0] != null) toShare[0].delete();
                AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                return;
            }

            final boolean shareMultiple = isMultiple;
            boolean merged = split && antisplit && toShare[0] != null;
            if (merged && host.signApk && UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences").getBoolean("autosign", true)) {
                File toSign = toShare[0];
                if (preAuth != null) {
                    AppExecutors.runOnUiIfAlive(host, () -> APKExtractorExtractOps.signFilesThen(host, Collections.singletonList(toSign), preAuth,
                            () -> fireSingleShareIntent(host, fileUris, shareMultiple, toSign)));
                } else {
                    AppExecutors.runOnUiIfAlive(host, () -> APKExtractorSigningAuthOps.requireSigningAuth(host,
                            cfg -> APKExtractorExtractOps.signFilesThen(host, Collections.singletonList(toSign), cfg,
                                    () -> fireSingleShareIntent(host, fileUris, shareMultiple, toSign))));
                }
            } else if (shareMultiple || toShare[0] != null) {
                AppExecutors.runOnUiIfAlive(host, () -> fireSingleShareIntent(host, fileUris, shareMultiple, toShare[0]));
            }
        });
        pm.bindFuture(future);
    }

    static void fireSingleShareIntent(APKExtractorActivity host, ArrayList<Uri> fileUris, boolean isMultiple, File single) {
        Intent intent;
        if (isMultiple) {
            intent = new Intent(Intent.ACTION_SEND_MULTIPLE)
                    .setType("application/vnd.android.package-archive")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, fileUris);
        } else {
            Uri u = FileProvider.getUriForFile(host, "io.github.abdurazaaqmohammed.MPManager.provider", single);
            intent = new Intent(Intent.ACTION_SEND)
                    .setType("application/vnd.android.package-archive")
                    .putExtra(Intent.EXTRA_STREAM, u);
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        host.startActivity(Intent.createChooser(intent, host.rss.getString(R.string.share_apk)));
    }
}
