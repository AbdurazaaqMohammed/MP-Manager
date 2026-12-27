package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkDeepOptimizeReport;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkDeepOptimizeTools;
import io.github.abdurazaaqmohammed.re.apk.ApkDeepOptimizer;
import io.github.abdurazaaqmohammed.re.apk.deepopt.OptimizerReport;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Bridge to deep APK optimization with report counters. */
public final class ApkDeepOptimizeToolsBridge implements ApkDeepOptimizeTools {

    private final Context context;

    public ApkDeepOptimizeToolsBridge() {
        this(null);
    }

    public ApkDeepOptimizeToolsBridge(Context context) {
        this.context = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public File optimizeApk(File inputApk, List<String> filesToDelete) throws Exception {
        if (inputApk == null) throw new IllegalArgumentException("Input APK is required");
        ApkDeepOptimizer.Result r = ApkDeepOptimizer.optimizeWithReport(
                context, inputApk, toSet(filesToDelete), settings(), MiscBridgeLogs.NOOP);
        return r.file;
    }

    @Override
    public ApkDeepOptimizeReport optimizeApkWithReport(File inputApk, List<String> filesToDelete) throws Exception {
        if (inputApk == null) throw new IllegalArgumentException("Input APK is required");
        ApkDeepOptimizer.Result r = ApkDeepOptimizer.optimizeWithReport(
                context, inputApk, toSet(filesToDelete), settings(), MiscBridgeLogs.NOOP);
        OptimizerReport p = r.report;
        if (p == null) {
            return new ApkDeepOptimizeReport(r.file, 0, 0, 0, 0, 0, 0, 0, false, false, false, false, false, null);
        }
        return new ApkDeepOptimizeReport(r.file, p.classesTotal, p.classesRemoved, p.methodsRemoved,
                p.fieldsRemoved, p.entriesRemoved, p.filesRemoved, p.passesUsed, p.fixedPoint,
                p.reflectionMode, p.allResourcesKept, p.dynamicNameKeep, p.fellBackToRepack, p.fallbackReason);
    }

    private SharedPreferences settings() {
        return context != null ? PreferenceManager.getDefaultSharedPreferences(context) : null;
    }

    private static Set<String> toSet(List<String> files) {
        if (files == null || files.isEmpty()) return null;
        return new HashSet<>(files);
    }
}
