// APKExtractorActivity multi-select batch extract actions. Bodies move verbatim from APKExtractorActivity.

package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkExtract;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.apk.extract.ApkExtractPort;
import io.github.abdu.domain.apk.extract.PackageDetails;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.Future;

public final class APKExtractorBatchExtractOps {
    private APKExtractorBatchExtractOps() {}

    // Public so the instrumented batch-extract regression test in the
    // feature.apk package can drive the branch directly. The multi-select UI
    // path is the only in-app caller.
    public static void performAction(APKExtractorActivity host, int whichAction, AppRecyclerViewAdapter adapter) {
        File appFolder = APKExtractorPortOps.getAppFolder(host);
        final List<Integer> itemsToProcess = adapter.selectedPositions();

        String path = appFolder.getPath();
        boolean singleItem = itemsToProcess.size() == 1;
        // No shared progress dialog here: each branch owns the UI it needs.
        // Case 0 shows one determinate batch dialog, case 1 (share) builds
        // its own, cases 2-7 create one scoped to the branch, and the
        // elevated-op cases (8+) replace it with their confirmation dialogs.
        // A dialog shown here and dismissed only by some branches is exactly
        // the orphaned-spinner bug this structure prevents.
        switch (whichAction) {
            case 0: {
                // One determinate dialog for the whole batch: the bar advances
                // 1/N per finished APK while a bounded pool extracts in
                // parallel. Concurrency is capped at min(4, availableProcessors)
                // workers (not one cached-pool thread per selected APK, which
                // made a large selection spawn unbounded concurrent merges /
                // copies); the pool is shut down by the tail thread below.
                // Cancel stops the queue and unwinds the running copies
                // (doExtract checkpoints + copyFile listener); finished APKs
                // are complete files and stay.
                final int total = itemsToProcess.size();
                if (total == 0) break;
                // Authenticate before the batch starts when antisplit
                // outputs will be autosigned, instead of prompting only
                // after every extraction has finished.
                boolean willSignBatch = host.antisplit && host.signApk
                        && UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences").getBoolean("autosign", true);
                if (willSignBatch) {
                    boolean anySplit = false;
                    try {
                        for (int i : itemsToProcess) {
                            if (adapter.filteredAppInfoList.get(i).isSplit) { anySplit = true; break; }
                        }
                    } catch (Exception ignored) {
                    }
                    willSignBatch = anySplit;
                }
                if (willSignBatch) {
                    APKExtractorSigningAuthOps.requireSigningAuth(host, cfg -> APKExtractorExtractOps.runBatchExtract(host, adapter, itemsToProcess, path, host.antisplit, singleItem, cfg));
                } else {
                    APKExtractorExtractOps.runBatchExtract(host, adapter, itemsToProcess, path, host.antisplit, singleItem, null);
                }
                break;
            }
            case 1:
                APKExtractorShareOps.share(host, host.antisplit, itemsToProcess);
                break;
            case 2: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(host, false)
                        .setOperation(R.string.extract_apks)
                        .setCancellable(true)
                        .setHideable(true)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> future = AppExecutors.io().submit(() -> {
                    String thing = "resources.arsc";
                    ApkExtractPort extract = UiPortsApkExtract.apkExtractOperations();
                    String lastDestName = null;
                    boolean hadError = false;
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            PackageDetails ai = adapter.filteredAppInfoList.get(integer);
                            String packageName = ai.packageName;
                            String nameToSaveFile = host.saveWithPkgName ? packageName : ai.name;
                            String destName = nameToSaveFile + " v" + ai.versionName + ' ' + thing;
                            try {
                                pm.setText(host.rss.getString(R.string.extracting, destName));
                                extract.extractArchiveEntry(new File(ai.filePath), thing,
                                        extract.unusedFile(appFolder, destName));
                                lastDestName = destName;
                            } catch (Exception e) {
                                hadError = true;
                                if (!pm.isCancelling() && !TransferCancelledException.isCancellation(e)) {
                                    new ErrorUtil(host).showError(e);
                                }
                            }
                            pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                            pm.setItems(i + 1, itemsToProcessSize);
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    final String finalDestName = lastDestName;
                    final boolean ok = !pm.isCancelling() && !hadError && finalDestName != null;
                    if (ok) {
                        AppExecutors.runOnUiIfAlive(host, APKExtractorNavOps.showFinishedDialog(host, singleItem ? path + File.separator + finalDestName : path, null));
                    } else if (pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(future);
                }
                break;

            case 3: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(host, false)
                        .setOperation(R.string.extract_apks)
                        .setControllable(true)
                        .setHideable(true)
                        .show();
                if (!singleItem) {
                    pm.setProgress(0, Math.max(1, itemsToProcessSize));
                    pm.setItems(0, itemsToProcessSize);
                }
                Future<?> futureDex = AppExecutors.io().submit(() -> {
                    ApkExtractPort extract = UiPortsApkExtract.apkExtractOperations();
                    String lastDestName = null;
                    boolean hadError = false;
                    try {
                        for (int j = 0; j < itemsToProcessSize; j++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            PackageDetails ai = adapter.filteredAppInfoList.get(itemsToProcess.get(j));
                            String destName = (host.saveWithPkgName ? ai.packageName : ai.name) + " v" + ai.versionName + " classes.zip";
                            File outFile = extract.unusedFile(appFolder, destName);
                            try {
                                extract.extractDexZip(new File(ai.filePath), outFile,
                                        APKExtractorExtractOps.dexProgress(host, pm, destName, singleItem));
                                if (pm.isCancelling()) {
                                    outFile.delete();
                                    break;
                                }
                                lastDestName = destName;
                            } catch (TransferCancelledException e) {
                                outFile.delete();
                                break;
                            } catch (Exception e) {
                                outFile.delete();
                                hadError = true;
                                if (!pm.isCancelling() && !TransferCancelledException.isCancellation(e)) {
                                    new ErrorUtil(host).showError(e);
                                }
                            }
                            if (!singleItem) {
                                pm.setProgress(j + 1, Math.max(1, itemsToProcessSize));
                                pm.setItems(j + 1, itemsToProcessSize);
                            }
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    final String finalDestName = lastDestName;
                    final boolean ok = !pm.isCancelling() && !hadError && finalDestName != null;
                    if (ok) {
                        AppExecutors.runOnUiIfAlive(host, APKExtractorNavOps.showFinishedDialog(host, singleItem ? path + File.separator + finalDestName : path, null));
                    } else if (pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(futureDex);
                }
                break;

            case 4: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(host, false)
                        .setOperation(R.string.extract_apks)
                        .setCancellable(true)
                        .setHideable(true)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureManifest = AppExecutors.io().submit(() -> {
                    String am = "AndroidManifest.xml";
                    ApkExtractPort extract = UiPortsApkExtract.apkExtractOperations();
                    String lastDestName = null;
                    boolean hadError = false;
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            PackageDetails ai = adapter.filteredAppInfoList.get(integer);
                            String packageName = ai.packageName;
                            String destName = singleItem ? am : (host.saveWithPkgName ? packageName : ai.name) + " v" + ai.versionName + ' ' + am;
                            try {
                                pm.setText(host.rss.getString(R.string.extracting, destName));
                                extract.extractArchiveEntry(new File(ai.filePath), am,
                                        extract.unusedFile(appFolder, destName));
                                lastDestName = destName;
                            } catch (Exception e) {
                                hadError = true;
                                if (!pm.isCancelling() && !TransferCancelledException.isCancellation(e)) {
                                    new ErrorUtil(host).showError(e);
                                }
                            }
                            pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                            pm.setItems(i + 1, itemsToProcessSize);
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    final String finalDestName = lastDestName;
                    final boolean ok = !pm.isCancelling() && !hadError && finalDestName != null;
                    if (ok) {
                        AppExecutors.runOnUiIfAlive(host, APKExtractorNavOps.showFinishedDialog(host, singleItem ? path + File.separator + finalDestName : path, null));
                    } else if (pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(futureManifest);
                }
                break;

            case 5: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(host, false)
                        .setOperation(R.string.extract_apks)
                        .setControllable(true)
                        .setHideable(true)
                        .show();
                if (!singleItem) {
                    pm.setProgress(0, Math.max(1, itemsToProcessSize));
                    pm.setItems(0, itemsToProcessSize);
                }
                Future<?> futureBase = AppExecutors.io().submit(() -> {
                    ApkExtractPort extract = UiPortsApkExtract.apkExtractOperations();
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            PackageDetails ai = adapter.filteredAppInfoList.get(integer);
                            try {
                                final String pkgName = ai.packageName;
                                String name = (host.saveWithPkgName ? pkgName : ai.name) + " v" + ai.versionName + "_base.apk";
                                pm.setText(host.rss.getString(R.string.extracting, name));
                                extract.extractApk(new File(ai.filePath), pkgName, false, false,
                                        extract.unusedFile(appFolder, name), APKExtractorExtractOps.operationProgress(host, pm, false, singleItem));
                            } catch (TransferCancelledException ignored) {
                                break;
                            } catch (Exception e) {
                                if (TransferCancelledException.isCancellation(e)) break;
                                host.errorOccurred = true;
                                new ErrorUtil(host).showError(e);
                            }
                            if (!singleItem) {
                                pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                                pm.setItems(i + 1, itemsToProcessSize);
                            }
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    if (!pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(host, APKExtractorNavOps.showFinishedDialog(host, path, null));
                    } else {
                        AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(futureBase);
                }
                break;

            case 6: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(host, false)
                        .setOperation(R.string.extract_apks)
                        .setControllable(true)
                        .setHideable(true)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureLibs = AppExecutors.io().submit(() -> {
                    ApkExtractPort extract = UiPortsApkExtract.apkExtractOperations();
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            PackageDetails ai = adapter.filteredAppInfoList.get(integer);
                            try {
                                File outputDir = extract.unusedFile(appFolder,
                                        (host.saveWithPkgName ? ai.packageName : ai.name) + " libs");
                                extract.extractNativeLibs(new File(ai.filePath), outputDir,
                                        APKExtractorExtractOps.operationProgress(host, pm, true));
                            } catch (TransferCancelledException ignored) {
                                break;
                            } catch (Exception e) {
                                if (TransferCancelledException.isCancellation(e)) break;
                                host.errorOccurred = true;
                                new ErrorUtil(host).showError(e);
                            }
                            pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                            pm.setItems(i + 1, itemsToProcessSize);
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    if (!pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(host, APKExtractorNavOps.showFinishedDialog(host, path, null));
                    } else {
                        AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(futureLibs);
                }
                break;

            case 7: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(host, false)
                        .setOperation(R.string.extract_apks)
                        .setCancellable(true)
                        .setHideable(true)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureIcons = AppExecutors.io().submit(() -> {
                    ApkExtractPort extract = UiPortsApkExtract.apkExtractOperations();
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            PackageDetails ai = adapter.filteredAppInfoList.get(integer);
                            String name = (host.saveWithPkgName ? ai.packageName : ai.name) + " v" + ai.versionName + "_icon.png";
                            pm.setText(host.rss.getString(R.string.extracting, name));
                            try {
                                File outFile = extract.unusedFile(appFolder, name);
                                if (!extract.writeAppIconPng(ai.packageName, outFile)) {
                                    throw new IOException("Could not write icon for " + ai.packageName);
                                }
                            } catch (Exception e) {
                                host.errorOccurred = true;
                                new ErrorUtil(host).showError(e);
                            }
                            pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                            pm.setItems(i + 1, itemsToProcessSize);
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    if (!pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(host, APKExtractorNavOps.showFinishedDialog(host, path, null));
                    } else {
                        AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(futureIcons);
                }
                break;
            case 8:
                APKExtractorAppActionOps.confirmBatchUninstall(host, APKExtractorAppActionOps.batchTargets(host, adapter, itemsToProcess));
                break;
            case 9:
                APKExtractorAppActionOps.confirmElevatedBatch(host, R.string.clear_app_data, R.string.batch_clear_data,
                        APKExtractorAppActionOps.batchTargets(host, adapter, itemsToProcess),
                        pkg -> APKExtractorAppActionOps.elevatedExec(host, "pm clear", pkg, true));
                break;
            case 10:
                APKExtractorAppActionOps.confirmElevatedBatch(host, R.string.force_stop, R.string.batch_force_stop,
                        APKExtractorAppActionOps.batchTargets(host, adapter, itemsToProcess),
                        pkg -> APKExtractorAppActionOps.elevatedExec(host, "am force-stop", pkg, true));
                break;
            case 11:
                APKExtractorAppActionOps.confirmElevatedBatch(host, R.string.enable_app, R.string.batch_enable,
                        APKExtractorAppActionOps.batchTargets(host, adapter, itemsToProcess),
                        pkg -> APKExtractorAppActionOps.elevatedExec(host, "pm enable", pkg, false));
                break;
            case 12:
                APKExtractorAppActionOps.confirmElevatedBatch(host, R.string.disable_app, R.string.batch_disable,
                        APKExtractorAppActionOps.batchTargets(host, adapter, itemsToProcess),
                        pkg -> APKExtractorAppActionOps.elevatedExec(host, "pm disable-user --user 0", pkg, true));
                break;
        }
    }
}
