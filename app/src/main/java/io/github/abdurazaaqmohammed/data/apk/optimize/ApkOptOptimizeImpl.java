package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBatchCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBatchResult;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDeepOptResult;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDeepOptimizePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptEntryProgress;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptOptimizeEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptOptimizePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSigner;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/** Fast repack and batch optimize orchestration delegating to existing engines. */
public final class ApkOptOptimizeImpl implements ApkOptOptimizePort {
    private final Context context;
    private final ApkOptOptimizeEnginePort optimizeEngine;

    public ApkOptOptimizeImpl(Context context, ApkOptOptimizeEnginePort optimizeEngine) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        this.optimizeEngine = optimizeEngine;
    }

    @Override
    public File optimizeFast(File apk, boolean deleteFiles, ApkOptLogCallback logger,
                             final ApkOptEntryProgress progress, ApkOptTaskControl control)
            throws Exception {
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        final TransferControl transfer = new TransferControl();
        ApkOptDataSupport.checkpoint(transfer, control);
        APKLogger apkLogger = ApkOptDataSupport.logger(logger, null, transfer, control);
        ApkZipAlignUtil.ProgressCallback entryProgress = null;
        if (progress != null) {
            entryProgress = new ApkZipAlignUtil.ProgressCallback() {
                @Override
                public void onEntry(int done, int total, String name) {
                    ApkOptDataSupport.checkpoint(transfer, control);
                    progress.onProgress(done, total, name);
                }
            };
        }
        File result = optimizeEngine.optimize(apk, deleteFiles, settings, apkLogger,
                transfer, entryProgress);
        ApkOptDataSupport.checkpoint(transfer, control);
        return result;
    }

    @Override
    public ApkOptBatchResult optimizeBatch(List<File> targets, boolean deepOpt, boolean delFiles,
                                           boolean sign, ApkOptDeepOptimizePort deepPort,
                                           ApkOptSigner signer, final ApkOptBatchCallback callback,
                                           ApkOptTaskControl control) {
        final List<File> list = targets == null ? new ArrayList<File>() : new ArrayList<>(targets);
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        List<String> filesToDelete = delFiles
                ? new ArrayList<>(optimizeEngine.resolveFilesToDelete(settings)) : null;
        final ApkOptLogCallback engineLog = callback == null ? null
                : new ApkOptLogCallback() {
                    @Override
                    public void onLog(String message) {
                        callback.onLog(message);
                    }
                };

        int failed = 0;
        int fellBack = 0;
        boolean cancelled = false;
        boolean oom = false;
        Throwable lastError = null;
        StringBuilder failures = new StringBuilder();
        int totalTargets = Math.max(1, list.size());
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            for (int i = 0; i < list.size(); i++) {
                if (ApkOptDataSupport.isCancelled(control)) {
                    throw new CancellationException("Operation cancelled");
                }
                File apk = list.get(i);
                final int itemStart = (i * 100) / totalTargets;
                int itemEnd = ((i + 1) * 100) / totalTargets;
                boolean willSign = sign && signer != null;
                final int splitPct = willSign
                        ? itemStart + ((itemEnd - itemStart) * 80) / 100 : itemEnd;
                if (callback != null) {
                    callback.onItemStart(i, totalTargets, apk.getName());
                    callback.onItemCount(i, totalTargets);
                    callback.onProgress(itemStart, 100);
                }
                try {
                    File opt;
                    if (deepOpt) {
                        if (deepPort == null) {
                            throw new IllegalArgumentException("Missing deep optimizer port");
                        }
                        reportOverall(callback, itemStart + ((splitPct - itemStart) * 20) / 100);
                        ApkOptDeepOptResult res = deepPort.optimize(apk, filesToDelete,
                                engineLog, null, control);
                        opt = res.getFile();
                        if (res.isFellBackToRepack()) fellBack++;
                        reportOverall(callback, splitPct);
                    } else {
                        final TransferControl transfer = new TransferControl();
                        APKLogger fastLogger = ApkOptDataSupport.logger(engineLog, null,
                                transfer, control);
                        ApkZipAlignUtil.ProgressCallback entryProgress =
                                new ApkZipAlignUtil.ProgressCallback() {
                                    @Override
                                    public void onEntry(int done, int total, String name) {
                                        ApkOptDataSupport.checkpoint(transfer, control);
                                        if (callback != null) {
                                            int clampedTotal = Math.max(1, total);
                                            int clampedDone = Math.max(0, Math.min(done, clampedTotal));
                                            int pct = itemStart + (int) (((long) clampedDone
                                                    * (splitPct - itemStart)) / clampedTotal);
                                            callback.onProgress(pct, 100);
                                            callback.onCurrentFile(name);
                                        }
                                    }
                                };
                        opt = optimizeEngine.optimize(apk, delFiles, settings, fastLogger,
                                transfer, entryProgress);
                    }
                    if (willSign) {
                        if (ApkOptDataSupport.isCancelled(control)) {
                            throw new CancellationException("Operation cancelled");
                        }
                        signer.sign(opt, opt);
                    }
                    reportOverall(callback, itemEnd);
                    if (callback != null) callback.onItemCount(i + 1, totalTargets);
                } catch (TransferCancelledException | CancellationException cancelledEx) {
                    cancelled = true;
                    break;
                } catch (Throwable t) {
                    if (ApkOptDataSupport.isCancelled(control) || t instanceof InterruptedException) {
                        cancelled = true;
                        break;
                    }
                    failed++;
                    lastError = t;
                    failures.append(apk.getName()).append(": ").append(t.getMessage()).append('\n');
                    if (callback != null) {
                        callback.onLog("FAILED: " + apk.getName() + " - " + t);
                    }
                    if (t instanceof OutOfMemoryError) {
                        oom = true;
                        System.gc();
                        break;
                    }
                }
            }
        } catch (TransferCancelledException | CancellationException cancelledEx) {
            cancelled = true;
        }

        Exception lastException = null;
        if (lastError instanceof Exception) {
            lastException = (Exception) lastError;
        } else if (lastError != null) {
            lastException = new IOException(String.valueOf(lastError.getMessage()), lastError);
        }
        String lastMessage = lastError == null ? null : lastError.getMessage();
        return new ApkOptBatchResult(list.size(), failed, fellBack, cancelled, oom,
                failures.toString(), lastMessage, lastException);
    }

    private static void reportOverall(ApkOptBatchCallback callback, int pct) {
        if (callback != null) callback.onProgress(pct, 100);
    }
}
