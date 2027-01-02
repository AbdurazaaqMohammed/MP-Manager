// APKExtractorActivity extract, batch extract and signing progress. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkExtract;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.apk.extract.ApkExtractPort;
import io.github.abdu.domain.apk.extract.ApkSigningConfig;
import io.github.abdu.domain.apk.extract.OperationProgress;
import io.github.abdu.domain.apk.extract.PackageDetails;
import io.github.abdu.domain.apk.extract.ProtectionInfo;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import io.github.abdu.domain.apk.ExtractSizeRules;

public final class APKExtractorExtractOps {
    static OperationProgress operationProgress(APKExtractorActivity host,
            ProgressManager pm, boolean forwardMessages, boolean reportBytes, boolean formatExtracting) {
        return new OperationProgress() {
            @Override public void onMessage(String message) {
                if (forwardMessages && pm != null && message != null) {
                    pm.setText(formatExtracting ? host.rss.getString(R.string.extracting, message) : message);
                }
            }

            @Override public void update(long done, long total) {
                if (reportBytes && pm != null && total > 0L) pm.setBytes(done, total);
            }

            @Override public boolean isCancelled() {
                return pm != null && (pm.isCancelling() || Thread.currentThread().isInterrupted());
            }

            @Override public void checkpoint() {
                if (pm != null) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                        throw new TransferCancelledException();
                    }
                    pm.control().checkpoint();
                } else if (Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException();
                }
            }
        };
    }

    static OperationProgress dexProgress(APKExtractorActivity host, ProgressManager pm, String destName, boolean reportBytes) {
        return new OperationProgress() {
            @Override public void onMessage(String message) {
                if (pm != null && message != null) {
                    pm.setText(host.rss.getString(R.string.extracting_to, message, destName));
                }
            }

            @Override public void update(long done, long total) {
                if (reportBytes && pm != null && total > 0L) pm.setBytes(done, total);
            }

            @Override public boolean isCancelled() {
                return pm != null && (pm.isCancelling() || Thread.currentThread().isInterrupted());
            }

            @Override public void checkpoint() {
                if (pm != null) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                        throw new TransferCancelledException();
                    }
                    pm.control().checkpoint();
                } else if (Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException();
                }
            }
        };
    }

    static void runBatchExtract(APKExtractorActivity host,
            AppRecyclerViewAdapter adapter, List<Integer> itemsToProcess, String path, boolean antisplit, boolean singleItem, ApkSigningConfig preAuth) {
        final int total = itemsToProcess.size();
        if (total == 0) return;
        // Reset the stale-flag hazard: showFinishedDialog consumes
        // errorOccurred, so a flag left by an earlier failed action
        // must not suppress this batch's success dialog.
        host.errorOccurred = false;
        final AppRecyclerViewAdapter a = adapter;
        final ApkExtractPort extractPort = UiPortsApkExtract.apkExtractOperations();
        ProgressManager batch = new ProgressManager(host, false);
        batch.setOperation(R.string.extract_apks);
        if (!singleItem) {
            batch.setTotal(total);
            batch.setProgress(0, total);
        }
        batch.setControllable(true);
        batch.setHideable(true);
        batch.setConfirmCancel(false);
        batch.show();
        final int workers = Math.min(4, Math.max(1, Runtime.getRuntime().availableProcessors()));
        final ExecutorService batchPool = AppExecutors.fixedWorkerPool(workers);
        batch.onCancel(batchPool::shutdownNow);
        // finished drives the bar (every settled item); succeeded /
        // failures / cancelled drive the honest final report, so a
        // cancelled run never reads as plain success.
        java.util.concurrent.atomic.AtomicInteger finished = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger succeeded = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger failures = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger cancelled = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicReference<Exception> firstError = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(total);
        final boolean batchAutosign = host.signApk && UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences").getBoolean("autosign", true);
        final List<File> toAutoSign = Collections.synchronizedList(new ArrayList<>());
        final java.util.concurrent.atomic.AtomicReference<File> singleOutput = new java.util.concurrent.atomic.AtomicReference<>();
        final Set<String> reservedOutputs = Collections.synchronizedSet(new HashSet<>());
        final boolean formatExtractingLabel = singleItem && !antisplit;
        final OperationProgress batchProgress = operationProgress(host, batch, singleItem, singleItem, formatExtractingLabel);
        for (int i = 0; i < total; i++) {
            final PackageDetails ai = a.filteredAppInfoList.get(itemsToProcess.get(i));
            batch.setText(ai.name);
            batchPool.execute(() -> {
                // Reserve an unused target path before work starts so cancel
                // or failure cleanup only ever removes this worker's own file.
                File target = null;
                try {
                    target = extractPort.reserveUnusedFile(reservedOutputs, APKExtractorPortOps.getAppFolder(host),
                            host.buildExtractFileName(ai, antisplit));
                    batch.control().checkpoint();
                    File extracted = extractPort.extractApk(new File(ai.filePath), ai.packageName,
                            ai.isSplit, antisplit, target, batchProgress);
                    succeeded.incrementAndGet();
                    if (singleItem) singleOutput.compareAndSet(null, extracted);
                    if (batchAutosign && LegacyUtils.aboveSdk20 && ai.isSplit && antisplit) {
                        toAutoSign.add(extracted);
                    }
                } catch (TransferCancelledException e) {
                    cancelled.incrementAndGet();
                    if (target != null) target.delete();
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e)) {
                        cancelled.incrementAndGet();
                    } else {
                        failures.incrementAndGet();
                        firstError.compareAndSet(null, e);
                    }
                    if (target != null) target.delete();
                } finally {
                    if (!singleItem) batch.setProgress(finished.incrementAndGet(), total);
                    else finished.incrementAndGet();
                    latch.countDown();
                }
            });
        }
        final String batchPath = path;
        final boolean batchSingle = singleItem;
        AppExecutors.io().execute(() -> {
            try {
                latch.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                batchPool.shutdownNow();
                return;
            }
            batchPool.shutdown();
            AppExecutors.runOnUiIfAlive(host, () -> {
                batch.onFinished();
                batch.dismiss();
                final int failed = failures.get();
                final int cancelledCount = cancelled.get();
                // Honest final report, unchanged from main except the
                // single-item dialog now locates the exact output
                // file instead of just the folder.
                Runnable report = () -> {
                    if (failed == 0 && cancelledCount == 0) {
                        if (batchSingle) {
                            File single = singleOutput.get();
                            APKExtractorNavOps.showFinishedDialog(host, single != null ? single.getPath() : batchPath, null).run();
                        } else APKExtractorAppActionOps.feedback(host, host.getString(R.string.batch_done_x, total));
                    } else {
                        if (failed > 0) new ErrorUtil(host).showError(firstError.get());
                        // Report cancellations honestly alongside any
                        // failure dialog: an all-cancelled batch must not
                        // claim "Done: <total>".
                        if (cancelledCount > 0) APKExtractorAppActionOps.feedback(host, 
                                host.getString(R.string.batch_done_failed_cancelled,
                                        succeeded.get(), failed, cancelledCount));
                    }
                };
                // Batch autosign phase: sign every successfully
                // extracted antisplit output before reporting, under
                // one authenticated key config. Per-file sign failures
                // do not abort the loop; a cancelled sibling never
                // blocks signing of outputs that did complete.
                List<File> toSign;
                synchronized (toAutoSign) {
                    toSign = new ArrayList<>(toAutoSign);
                }
                if (toSign.isEmpty()) {
                    report.run();
                    return;
                }
                final List<File> signTargets = toSign;
                if (preAuth != null) {
                    signBatchOutputs(host, signTargets, preAuth, report);
                } else {
                    APKExtractorSigningAuthOps.requireSigningAuth(host,
                            cfg -> signBatchOutputs(host, signTargets, cfg, report),
                            () -> {
                                APKExtractorAppActionOps.feedback(host, host.getString(R.string.log_inject_unsigned));
                                report.run();
                            });
                }
            });
        });
    }

    static void signBatchOutputs(APKExtractorActivity host, List<File> signTargets, ApkSigningConfig config, Runnable report) {
        ProgressManager signPm = new ProgressManager(host, false)
                .setOperation(R.string.signing_card)
                .setCancellable(true)
                .setHideable(true);
        signPm.setProgress(0, 100);
        signPm.show();
        int totalSignTargets = ExtractSizeRules.defaultInstance.clampMin(signTargets.size());
        Future<?> signFuture = AppExecutors.io().submit(() -> {
            Exception firstSignError = null;
            int signDone = 0;
            try {
                for (File toSignFile : signTargets) {
                    if (signPm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    signPm.setText(host.getString(R.string.signing, toSignFile.getName()));
                    int startPct = ExtractSizeRules.defaultInstance.percentProgress(signDone, totalSignTargets);
                    int endPct = ExtractSizeRules.defaultInstance.percentProgress(signDone + 1, totalSignTargets);
                    try {
                        UiPortsApkExtract.apkExtractInstallAnalysis().signApkFiles(
                                Collections.singletonList(toSignFile), config,
                                host.controlProgress(signPm));
                    } catch (Exception e) {
                        if (TransferCancelledException.isCancellation(e) || signPm.isCancelling()) break;
                        if (firstSignError == null) firstSignError = e;
                    }
                    signDone++;
                    signPm.setProgress(endPct, 100);
                }
            } finally {
                signPm.onFinished();
                signPm.dismiss();
            }
            final Exception signError = firstSignError;
            final boolean signCancelled = signPm.isCancelling();
            AppExecutors.runOnUiIfAlive(host, () -> {
                report.run();
                if (signError != null) new ErrorUtil(host).showError(signError);
                else if (signCancelled) APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled));
            });
        });
        signPm.bindFuture(signFuture);
    }

    static void extract(APKExtractorActivity host, int pos, boolean antisplit, boolean showFinishedDialog) {
        PackageDetails ai = APKExtractorAdapterOps.getCurrentAdapter(host).filteredAppInfoList.get(pos);
        if (LegacyUtils.aboveSdk20 && ai.isSplit && antisplit && ai.filePath != null) {
            File baseApk = new File(ai.filePath);
            File apkDirectory = baseApk.getParentFile();
            ProtectionInfo prot = UiPortsApkExtract.apkExtractInstallAnalysis().checkProtection(apkDirectory);
            if (prot.isProtected) {
                DialogUtil.showStyled(BaseDialog.builder(host)
                        .setTitle(R.string.protected_app_warning_title)
                        .setMessage(host.getString(R.string.antisplit_protected_warning_msg, prot.summary))
                        .setIcon(R.drawable.ic_circle_exclamation_24)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.proceed_anyway, (dialog, which) ->
                                performExtract(host, ai, true, showFinishedDialog)));
                return;
            }
        }
        performExtract(host, ai, antisplit, showFinishedDialog);
    }

    static void performExtract(APKExtractorActivity host, PackageDetails ai, boolean antisplit, boolean showFinishedDialog) {
        // Resolve the signing key before extraction starts when this run
        // will autosign, instead of prompting after the extract completes.
        boolean willAutosign = LegacyUtils.aboveSdk20 && ai.isSplit && antisplit && host.signApk
                && UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences").getBoolean("autosign", true);
        if (willAutosign) {
            APKExtractorSigningAuthOps.requireSigningAuth(host, cfg -> startPerformExtract(host, ai, antisplit, showFinishedDialog, cfg));
        } else {
            startPerformExtract(host, ai, antisplit, showFinishedDialog, null);
        }
    }

    static void startPerformExtract(APKExtractorActivity host, PackageDetails ai, boolean antisplit, boolean showFinishedDialog, ApkSigningConfig preAuth) {
        String fileNameString = host.buildExtractFileName(ai, antisplit);
        File output = new File(APKExtractorPortOps.getAppFolder(host), fileNameString);

        ProgressManager pm = new ProgressManager(host, false)
                .setOperation(R.string.extract_apks)
                .setText(host.rss.getString(R.string.extracting, fileNameString))
                .setControllable(true)
                .setHideable(true)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            File finalOutput = null;
            try {
                ApkExtractPort extract = UiPortsApkExtract.apkExtractOperations();
                File target = extract.unusedFile(output.getParentFile(), output.getName());
                finalOutput = extract.extractApk(new File(ai.filePath), ai.packageName, ai.isSplit,
                        antisplit, target, operationProgress(host, pm, true, true, !(ai.isSplit && antisplit)));
            } catch (TransferCancelledException ignored) {
                AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                return;
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)) {
                    AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                } else {
                    new ErrorUtil(host).showError(e);
                }
                return;
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            boolean wasSplit = LegacyUtils.aboveSdk20 && ai.isSplit;
            if (wasSplit && antisplit && host.signApk && UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences").getBoolean("autosign", true)) {
                File toSign = finalOutput;
                Runnable signThenFinish = () -> {
                    if (showFinishedDialog) AppExecutors.runOnUiIfAlive(host, APKExtractorNavOps.showFinishedDialog(host, toSign.getPath(), null));
                };
                if (preAuth != null) {
                    AppExecutors.runOnUiIfAlive(host, () -> signFilesThen(host, Collections.singletonList(toSign), preAuth, signThenFinish));
                } else {
                    AppExecutors.runOnUiIfAlive(host, () -> APKExtractorSigningAuthOps.requireSigningAuth(host,
                            cfg -> signFilesThen(host, Collections.singletonList(toSign), cfg, signThenFinish)));
                }
            } else if (showFinishedDialog) {
                AppExecutors.runOnUiIfAlive(host, APKExtractorNavOps.showFinishedDialog(host, finalOutput.getPath(), null));
            }
        });
        pm.bindFuture(future);
    }

    /** Signs each file in order under one progress dialog, then runs {@code onDone} on the UI thread. */
    static void signFilesThen(APKExtractorActivity host, List<File> files, ApkSigningConfig config, Runnable onDone) {
        ProgressManager signPm = new ProgressManager(host, false)
                .setOperation(R.string.signing_card)
                .setCancellable(true)
                .setHideable(true)
                .setProgress(0, 100)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                UiPortsApkExtract.apkExtractInstallAnalysis().signApkFiles(files, config,
                        host.signingProgress(signPm));
                if (!signPm.isCancelling() && !Thread.currentThread().isInterrupted()) {
                    if (onDone != null) AppExecutors.runOnUiIfAlive(host, onDone);
                } else {
                    AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                }
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || signPm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(host, () -> APKExtractorAppActionOps.feedback(host, host.getString(R.string.op_cancelled)));
                    return;
                }
                new ErrorUtil(host).showError(e);
            } finally {
                signPm.onFinished();
                signPm.dismiss();
            }
        });
        signPm.bindFuture(future);
    }

    static OperationProgress operationProgress(APKExtractorActivity host, ProgressManager pm, boolean forwardMessages) {
        return operationProgress(host, pm, forwardMessages, false, false);
    }

    static OperationProgress operationProgress(APKExtractorActivity host, ProgressManager pm, boolean forwardMessages, boolean reportBytes) {
        return operationProgress(host, pm, forwardMessages, reportBytes, false);
    }
}
