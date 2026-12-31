package io.github.abdurazaaqmohammed.data.system;

import android.content.Context;

import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.tools.logcat.LogLineEntry;
import io.github.abdurazaaqmohammed.domain.tools.logcat.LogcatCaptureMode;
import io.github.abdurazaaqmohammed.domain.tools.logcat.LogcatFilter;
import io.github.abdurazaaqmohammed.domain.tools.logcat.LogcatPort;
import io.github.abdurazaaqmohammed.util.misc.LogcatReader;

import java.util.function.Supplier;

/** Logcat logic adapter reusing the LogcatReader line parser and existing level/query rules. */
public final class LogcatPortImpl implements LogcatPort {

    private final Supplier<LogcatReader.Mode> modeSupplier;
    private static final String TIME_PATTERN = "MM-dd HH:mm:ss.SSS";

    private final Context appContext;
    private final Object parseLock = new Object();
    private LogcatReader parserReader;
    private Method parseMethod;

    public LogcatPortImpl(Context context, Supplier<LogcatReader.Mode> modeSupplier) {
        if (context == null) throw new IllegalArgumentException("context is required");
        if (modeSupplier == null) throw new IllegalArgumentException("modeSupplier is required");
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
        this.modeSupplier = modeSupplier;
    }

    @Override
    public String levelLetters() {
        return LogcatReader.LEVEL_LETTERS;
    }

    @Override
    public int levelIndexOf(char level) {
        int index = LogcatReader.LEVEL_LETTERS.indexOf(level);
        return index < 0 ? 0 : index;
    }

    @Override
    public char levelForIndex(int index) {
        String letters = LogcatReader.LEVEL_LETTERS;
        return index >= 0 && index < letters.length() ? letters.charAt(index) : '\0';
    }

    @Override
    public int minLevelForPosition(int position) {
        return position - 1;
    }

    @Override
    public int positionForMinLevel(int minLevel) {
        return Math.max(0, minLevel + 1);
    }

    @Override
    public String normalizeQuery(String rawQuery) {
        return rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public LogcatFilter createFilter(int minLevel, String rawQuery) {
        return new LogcatFilter(minLevel, normalizeQuery(rawQuery));
    }

    @Override
    public boolean matchesLine(LogLineEntry line, LogcatFilter filter) {
        if (filter == null) return line != null;
        return matchesLine(line, filter.minLevel, filter.query);
    }

    @Override
    public boolean matchesLine(LogLineEntry line, int minLevel, String query) {
        if (line == null) return false;
        if (minLevel >= 0 && line.levelIndex < minLevel) return false;
        String q = normalizeQuery(query);
        if (q.isEmpty()) return true;
        return (line.tag != null && line.tag.toLowerCase(Locale.ROOT).contains(q))
                || (line.content != null && line.content.toLowerCase(Locale.ROOT).contains(q))
                || (line.packageName != null && line.packageName.toLowerCase(Locale.ROOT).contains(q))
                || (line.uid != null && line.uid.toLowerCase(Locale.ROOT).contains(q))
                || (line.pid != null && line.pid.contains(q))
                || (line.tid != null && line.tid.contains(q));
    }

    @Override
    public String filterSubjectFor(LogLineEntry line) {
        if (line == null) return "?";
        return line.packageName != null ? line.packageName
                : (line.uid != null ? line.uid : "?");
    }

    @Override
    public LogLineEntry parseLogLine(String rawLine) {
        if (rawLine == null) return null;
        synchronized (parseLock) {
            try {
                ensureParserLocked();
                Object parsed = parseMethod.invoke(parserReader, rawLine);
                if (!(parsed instanceof LogcatReader.LogLine)) return null;
                return toEntry((LogcatReader.LogLine) parsed);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    @Override
    public String formatLogLine(LogLineEntry line) {
        if (line == null) return "";
        return new SimpleDateFormat(TIME_PATTERN, Locale.US).format(new Date(line.timeMs)) + " "
                + line.level + "/" + (line.packageName != null ? line.packageName : line.uid)
                + " " + line.pid + " " + line.tid + " " + line.tag + ": " + line.content;
    }

    @Override
    public List<String> defaultLogcatArguments() {
        return new ArrayList<>(Arrays.asList("logcat", "-v", "uid", "-v", "epoch"));
    }

    @Override
    public String defaultLogcatCommand() {
        return String.join(" ", defaultLogcatArguments());
    }

    @Override
    public LogcatCaptureMode determineCaptureMode() {
        LogcatReader.Mode mode = modeSupplier.get();
        return mode == null ? LogcatCaptureMode.OWN_APP : LogcatCaptureMode.valueOf(mode.name());
    }

    /** Creates an unstarted reader solely to reuse its private line parser; start() is never called. */
    private void ensureParserLocked() throws NoSuchMethodException {
        if (parserReader != null && parseMethod != null) return;
        LogcatReader reader = new LogcatReader(appContext, LogcatReader.Mode.OWN_APP);
        Method method = LogcatReader.class.getDeclaredMethod("parse", String.class);
        method.setAccessible(true);
        parserReader = reader;
        parseMethod = method;
    }

    private static LogLineEntry toEntry(LogcatReader.LogLine line) {
        return new LogLineEntry(line.id, line.timeMs, line.uid, line.pid, line.tid,
                line.packageName, line.level, line.tag, line.content, line.levelIndex());
    }
}
