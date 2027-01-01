package io.github.abdurazaaqmohammed.ui.apk.loginjection;

import android.content.Context;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.domain.loginjection.LogInjector;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Preference persistence helpers extracted from {@link LogInjectionDialog} under AGENTS 5.6.
 * Moved bodies are identical.
 */
public final class LogInjectionDialogHelper {

    static final String PREF_CONSTRUCTORS = "log_inject_constructors";
    static final String PREF_STATIC_INIT = "log_inject_static_init";
    static final String PREF_SKIP_LIBRARIES = "log_inject_skip_libraries";
    static final String PREF_SYNTHETIC = "log_inject_synthetic";
    static final String PREF_EXIT = "log_inject_exit";
    static final String PREF_FIELD_READS = "log_inject_field_reads";
    static final String PREF_FIELD_WRITES = "log_inject_field_writes";
    static final String PREF_ARGUMENTS = "log_inject_arguments";
    static final String PREF_RETURN_VALUES = "log_inject_return_values";
    static final String PREF_LEVEL = "log_inject_level";
    static final String PREF_OUTPUT_MODE = "log_inject_output_mode";
    static final String PREF_LOG_PATH = "log_inject_log_path";
    static final String[] LOG_LEVELS = {"v", "d", "i", "w", "e"};
    static final String[] OUTPUT_MODES = {
            LogInjector.OUTPUT_FILE_AND_LOGCAT,
            LogInjector.OUTPUT_FILE_ONLY,
            LogInjector.OUTPUT_LOGCAT_ONLY
    };

    private LogInjectionDialogHelper() {
    }

    public static LogInjector.Options loadOptions(ReHost context) {
        LogInjector.Options options = new LogInjector.Options();
        options.includeConstructors = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_CONSTRUCTORS, true);
        options.includeStaticInitializers = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_STATIC_INIT, false);
        options.skipLibraries = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_SKIP_LIBRARIES, true);
        options.includeSynthetic = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_SYNTHETIC, false);
        options.logExit = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_EXIT, true);
        options.logArguments = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_ARGUMENTS, false);
        options.logReturnValues = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_RETURN_VALUES, false);
        options.logFieldReads = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_FIELD_READS, false);
        options.logFieldWrites = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_FIELD_WRITES, false);
        options.logLevel = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getString(PREF_LEVEL, "d");
        options.outputMode = LogInjector.normalizeOutputMode(
                PreferenceManager.getDefaultSharedPreferences(context.context())
                        .getString(PREF_OUTPUT_MODE, LogInjector.OUTPUT_FILE_AND_LOGCAT));
        options.logFilePath = LogInjector.normalizeLogPath(
                PreferenceManager.getDefaultSharedPreferences(context.context())
                        .getString(PREF_LOG_PATH, LogInjector.DEFAULT_LOG_PATH));
        return options;
    }

    public static int savedOutputIndex(Context context) {
        String saved = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_OUTPUT_MODE, LogInjector.OUTPUT_FILE_AND_LOGCAT);
        for (int i = 0; i < OUTPUT_MODES.length; i++) {
            if (OUTPUT_MODES[i].equals(saved)) return i;
        }
        return 0;
    }

    public static LinearLayout.LayoutParams topMarginParams(Context context, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Extensions.dp2px(context, topDp);
        return lp;
    }

    public static int savedLevelIndex(Context context) {
        String saved = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_LEVEL, "d");
        for (int i = 0; i < LOG_LEVELS.length; i++) {
            if (LOG_LEVELS[i].equals(saved)) return i;
        }
        return 1;
    }

    public static void saveOptions(ReHost context, LogInjector.Options options) {
        PreferenceManager.getDefaultSharedPreferences(context.context()).edit()
                .putBoolean(PREF_CONSTRUCTORS, options.includeConstructors)
                .putBoolean(PREF_STATIC_INIT, options.includeStaticInitializers)
                .putBoolean(PREF_SKIP_LIBRARIES, options.skipLibraries)
                .putBoolean(PREF_SYNTHETIC, options.includeSynthetic)
                .putBoolean(PREF_EXIT, options.logExit)
                .putBoolean(PREF_ARGUMENTS, options.logArguments)
                .putBoolean(PREF_RETURN_VALUES, options.logReturnValues)
                .putBoolean(PREF_FIELD_READS, options.logFieldReads)
                .putBoolean(PREF_FIELD_WRITES, options.logFieldWrites)
                .putString(PREF_LEVEL, options.logLevel)
                .putString(PREF_OUTPUT_MODE, options.outputMode)
                .putString(PREF_LOG_PATH, options.logFilePath)
                .apply();
    }
}