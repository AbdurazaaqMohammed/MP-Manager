package io.github.abdurazaaqmohammed.feature.webpreview.model;

/** Single captured console, exception, or failed network request entry. */
public final class ConsoleLogEntry {
    public enum LogLevel {
        LOG,
        WARN,
        ERROR,
        NETWORK
    }

    public final long id;
    public final long timestampMs;
    public final LogLevel level;
    public final String message;
    public final String sourceUrl;
    public final int lineNumber;
    public final String stackTrace;
    public final String requestType;
    public final int httpStatus;

    public ConsoleLogEntry(long id, long timestampMs, LogLevel level, String message,
                           String sourceUrl, int lineNumber, String stackTrace,
                           String requestType, int httpStatus) {
        this.id = id;
        this.timestampMs = timestampMs;
        this.level = level;
        this.message = message == null ? "" : message;
        this.sourceUrl = sourceUrl == null ? "" : sourceUrl;
        this.lineNumber = lineNumber;
        this.stackTrace = stackTrace == null ? "" : stackTrace;
        this.requestType = requestType == null ? "" : requestType;
        this.httpStatus = httpStatus;
    }
}
