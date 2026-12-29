package io.github.abdurazaaqmohammed.domain.perf2;

import java.util.Locale;

/**
 * Formats elapsed milliseconds as a zero-padded minutes and seconds string.
 * Negative input is clamped to zero before formatting.
 * Minutes are not capped at an hour boundary.
 */
public final class ElapsedFormatRules {

    public static final ElapsedFormatRules defaultInstance = new ElapsedFormatRules();

    private ElapsedFormatRules() {
    }

    public String formatElapsedMs(long elapsedMs) {
        long totalSec = Math.max(0L, elapsedMs / 1000L);
        long mins = totalSec / 60L;
        long secs = totalSec % 60L;
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }
}
