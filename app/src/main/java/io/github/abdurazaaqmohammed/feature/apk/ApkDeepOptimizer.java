package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.util.io.FileUtils;

import android.content.Context;
import android.content.SharedPreferences;

import com.reandroid.apk.APKLogger;

import io.github.abdurazaaqmohammed.feature.apk.deepopt.DeepOptOptions;
import io.github.abdurazaaqmohammed.feature.apk.deepopt.DeepOptimizer;
import io.github.abdurazaaqmohammed.feature.apk.deepopt.OptimizerReport;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.Set;

public class ApkDeepOptimizer {

    public static final class Result {
        public final File file;
        public final OptimizerReport report;

        Result(File file, OptimizerReport report) {
            this.file = file;
            this.report = report;
        }
    }

    public static File optimize(Context context, File inputApk, APKLogger logger) throws Exception {
        return optimize(context, inputApk, null, null, logger);
    }

    public static File optimize(Context context, File inputApk, Set<String> filesToDelete,
                                SharedPreferences settings, APKLogger logger) throws Exception {
        return optimizeWithReport(context, inputApk, filesToDelete, settings, logger).file;
    }

    public static Result optimizeWithReport(Context context, File inputApk, Set<String> filesToDelete,
                                            SharedPreferences settings, APKLogger logger) throws Exception {
        return optimizeWithReport(context, inputApk, filesToDelete, settings, logger, null);
    }

    public static Result optimizeWithReport(Context context, File inputApk, Set<String> filesToDelete,
                                            SharedPreferences settings, APKLogger logger,
                                            TransferControl control) throws Exception {
        DeepOptOptions options = fromSettings(settings);
        File outFile = FileUtils.getUnusedFile(new File(inputApk.getParentFile(),
                FilenameUtils.getBaseName(inputApk.getName()) + "_deep.apk"));
        OptimizerReport report = DeepOptimizer.optimizeWithReport(inputApk, outFile, filesToDelete, options, logger, control);
        return new Result(outFile, report);
    }

    public static DeepOptOptions fromSettings(SharedPreferences settings) {
        DeepOptOptions options = new DeepOptOptions();
        if (settings == null) return options;
        options.preserveDebug = settings.getBoolean("deep_opt_preserve_debug", true);
        options.maxPasses = Math.max(0, Math.min(5, settings.getInt("deep_opt_max_passes", 0)));
        options.verifyOutput = settings.getBoolean("deep_opt_verify_output", true);
        options.removeResources = settings.getBoolean("deep_opt_remove_resources", false);
        options.removeClasses = settings.getBoolean("deep_opt_remove_classes", true);
        options.removeMethods = settings.getBoolean("deep_opt_remove_methods", true);
        options.removeFields = settings.getBoolean("deep_opt_remove_fields", true);
        options.shortenNames = settings.getBoolean("deep_opt_phase_b", false);
        options.safeMode = settings.getBoolean("deep_opt_safe_mode", true);
        return options;
    }
}
