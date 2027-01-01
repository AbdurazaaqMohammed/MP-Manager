package io.github.abdurazaaqmohammed.domain.tools.logcat;

import java.util.List;

/**
 * Pure logcat query/filter, line parsing, formatting, and argument/mode helpers.
 * Parsing delegates to the existing logcat line parser without starting a reader process or service.
 */
public interface LogcatPort {

    String levelLetters();

    /** Index in {@link #levelLetters()} for {@code level}, or 0 when unknown (matches LogLine.levelIndex). */
    int levelIndexOf(char level);

    /** Priority letter for a level index, or {@code '\0'} when out of range. */
    char levelForIndex(int index);

    /** Converts a level spinner position (0 = all levels) to the minimum level index (-1 = all). */
    int minLevelForPosition(int position);

    /** Converts a minimum level index (-1 = all) to the level spinner position. */
    int positionForMinLevel(int minLevel);

    String normalizeQuery(String rawQuery);

    LogcatFilter createFilter(int minLevel, String rawQuery);

    boolean matchesLine(LogLineEntry line, LogcatFilter filter);

    boolean matchesLine(LogLineEntry line, int minLevel, String query);

    /** Subject used by the long-press "filter by package" action (package, else uid, else "?"). */
    String filterSubjectFor(LogLineEntry line);

    /** Parses one uid/epoch logcat line; returns null for header/noise/unparseable lines. */
    LogLineEntry parseLogLine(String rawLine);

    String formatLogLine(LogLineEntry line);

    /** Default logcat argv ({@code logcat -v uid -v epoch}) as a fresh list. */
    List<String> defaultLogcatArguments();

    /** Default logcat command line derived from {@link #defaultLogcatArguments()}. */
    String defaultLogcatCommand();

    /** Resolves the preferred capture mode from enabled privilege channels without starting any service. */
    LogcatCaptureMode determineCaptureMode();
}
