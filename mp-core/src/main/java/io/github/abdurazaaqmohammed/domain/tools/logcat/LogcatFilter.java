package io.github.abdurazaaqmohammed.domain.tools.logcat;

/** Pure value filter settings: minimum level (-1 means all levels) and normalized text query. */
public final class LogcatFilter {
    public final int minLevel;
    public final String query;

    public LogcatFilter(int minLevel, String normalizedQuery) {
        this.minLevel = minLevel;
        this.query = normalizedQuery != null ? normalizedQuery : "";
    }
}
