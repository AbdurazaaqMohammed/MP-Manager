package io.github.abdurazaaqmohammed.re.impl.apktools.optimize;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDeepOptResult;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDeepOptimizePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.re.apk.ApkDeepOptimizer;
import io.github.abdurazaaqmohammed.re.apk.deepopt.OptimizerReport;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Bridges deep optimization requests to the RE deep optimizer with host preferences. */
public final class ApkOptDeepOptimizeBridge implements ApkOptDeepOptimizePort {
    private final Context context;

    public ApkOptDeepOptimizeBridge(Context context) {
        Context app = context == null ? null : context.getApplicationContext();
        this.context = app != null ? app : context;
    }

    @Override
    public ApkOptDeepOptResult optimize(File inputApk, List<String> filesToDelete,
                                        ApkOptLogCallback logger, ApkOptProgressCallback progress,
                                        ApkOptTaskControl control) throws Exception {
        Set<String> deleteSet = filesToDelete == null ? null : new HashSet<>(filesToDelete);
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        TransferControl transfer = new TransferControl();
        ApkOptBridgeSupport.checkpoint(transfer, control);
        APKLogger apkLogger = ApkOptBridgeSupport.logger(logger, progress, transfer, control);
        ApkDeepOptimizer.Result result;
        try (io.github.abdurazaaqmohammed.util.io.TransferControlLink link =
                     io.github.abdurazaaqmohammed.util.io.TransferControlLink.start(
                             transfer, control == null ? null : control::isCancelled)) {
            result = ApkDeepOptimizer.optimizeWithReport(
                    context, inputApk, deleteSet, settings, apkLogger, transfer);
        }
        ApkOptBridgeSupport.checkpoint(transfer, control);
        OptimizerReport report = result.report;
        return new ApkOptDeepOptResult(result.file, report.fellBackToRepack, report.fallbackReason,
                report.classesRemoved, report.methodsRemoved, report.fieldsRemoved,
                report.entriesRemoved, report.filesRemoved, report.passesUsed, report.fixedPoint);
    }
}
