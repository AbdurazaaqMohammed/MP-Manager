package io.github.abdurazaaqmohammed.ui.system;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.tools.logcat.LogLineEntry;
import io.github.abdurazaaqmohammed.domain.tools.logcat.LogcatFilter;
import io.github.abdurazaaqmohammed.domain.tools.logcat.LogcatPort;
import io.github.abdurazaaqmohammed.feature.system.crash.AppCrash;
import io.github.abdurazaaqmohammed.feature.system.crash.CrashType;
import io.github.abdurazaaqmohammed.util.misc.LogcatReader;

/**
 * Stateless filter, format, and label rules extracted from
 * {@link LogcatActivity}. Every method is static with explicit parameters;
 * no view state lives here.
 */
final class LogcatFilters {

    private LogcatFilters() {
    }

    /** Fixed crash-type colors (switch, not ordinal indexing). */
    public static int crashColor(CrashType type) {
        return switch (type) {
            case JAVA -> 0xFFF9A02B;
            case JNI -> 0xFF8E44AD;
            case ANR -> 0xFFE53935;
        };
    }

    /**
     * The filter bar searches every aspect of an entry - tag, message,
     * package, uid, pid, tid - which is what the long-press "search by"
     * actions rely on.
     */
    public static boolean matches(LogcatPort logcatPort, int minLevel, String query,
            LogcatReader.LogLine line) {
        if (line == null) return false;
        return logcatPort.matchesLine(toEntry(logcatPort, line), logcatPort.createFilter(minLevel, query));
    }

    public static LogLineEntry toEntry(LogcatPort logcatPort, LogcatReader.LogLine line) {
        if (line == null) return null;
        return new LogLineEntry(line.id, line.timeMs, line.uid, line.pid, line.tid,
                line.packageName, line.level, line.tag, line.content,
                logcatPort.levelIndexOf(line.level));
    }

    public static boolean matchesCrash(LogcatPort logcatPort, String query, AppCrash crash) {
        if (query.isEmpty()) return true;
        String q = logcatPort.normalizeQuery(query);
        if (crash.packageName != null
                && crash.packageName.toLowerCase(Locale.ROOT).contains(q)) return true;
        if (crash.crashType != null
                && crash.crashType.readableName.toLowerCase(Locale.ROOT).contains(q)) return true;
        // Search every line of the dump, not just the first; crash lines ignore the level filter.
        LogcatFilter crashLineFilter = logcatPort.createFilter(-1, q);
        for (LogcatReader.LogLine line : crash.lines) {
            if (line == null) continue;
            if (logcatPort.matchesLine(toEntry(logcatPort, line), crashLineFilter)) {
                return true;
            }
        }
        return false;
    }

    public static String formatLine(LogcatPort logcatPort, LogcatReader.LogLine line) {
        return logcatPort.formatLogLine(toEntry(logcatPort, line));
    }

    public static List<String> levelLabels(Context context) {
        List<String> labels = new ArrayList<>();
        labels.add(context.getString(R.string.logcat_level_all));
        labels.add(context.getString(R.string.logcat_level_verbose));
        labels.add(context.getString(R.string.logcat_level_debug));
        labels.add(context.getString(R.string.logcat_level_info));
        labels.add(context.getString(R.string.logcat_level_warning));
        labels.add(context.getString(R.string.logcat_level_error));
        labels.add(context.getString(R.string.logcat_level_fatal));
        labels.add(context.getString(R.string.logcat_level_silent));
        return labels;
    }
}