package io.github.abdurazaaqmohammed.domain.files;

import java.util.Locale;

public final class ByteUnitFormatRules {

    public static final ByteUnitFormatRules defaultInstance = new ByteUnitFormatRules();

    private ByteUnitFormatRules() {
    }

    public String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024f);
        if (bytes < 1024L * 1024 * 1024) {
            return String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f));
        }
        return String.format(Locale.US, "%.1f GB", bytes / (1024f * 1024f * 1024f));
    }
}
