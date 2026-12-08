package io.github.abdurazaaqmohammed.feature.files;

import androidx.annotation.NonNull;

/**
 * Classifies file modification timestamps to highlight recently modified files
 * in file listings.
 */
public final class RecentFileHighlighter {

    public static final long ONE_HOUR_MS = 60L * 60L * 1000L;
    public static final long ONE_DAY_MS = 24L * ONE_HOUR_MS;

    public enum RecencyTier {
        JUST_NOW,
        RECENT_24H,
        OLDER
    }

    private RecentFileHighlighter() {
    }

    @NonNull
    public static RecencyTier classify(long lastModifiedMs, long nowMs) {
        if (lastModifiedMs <= 0 || nowMs <= 0) return RecencyTier.OLDER;
        long ageMs = nowMs - lastModifiedMs;
        if (ageMs < 0) return RecencyTier.OLDER;
        if (ageMs <= ONE_HOUR_MS) return RecencyTier.JUST_NOW;
        if (ageMs <= ONE_DAY_MS) return RecencyTier.RECENT_24H;
        return RecencyTier.OLDER;
    }

    @NonNull
    public static String badgeFor(long lastModifiedMs, long nowMs) {
        RecencyTier tier = classify(lastModifiedMs, nowMs);
        switch (tier) {
            case JUST_NOW:
                return "NEW";
            case RECENT_24H:
                return "24h";
            default:
                return "";
        }
    }
}
