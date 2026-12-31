package io.github.abdurazaaqmohammed.domain.io;

import java.io.File;

/**
 * Pure progress arithmetic for the progress dialog.
 * Origin: util/io/ProgressManager.java (1719L).
 */
public final class ProgressMath {

    private ProgressMath() {
    }

    /**
     * Scales {@code done / total} into {@code [startPct..endPct]} out of 100.
     * Origin: ProgressManager.java:958-963 (setScaledProgress).
     */
    public static int scaledPercent(int done, int total, int startPct, int endPct) {
        int clampedTotal = Math.max(1, total);
        int clampedDone = Math.max(0, Math.min(done, clampedTotal));
        int pct = startPct + (int) (((long) clampedDone * (endPct - startPct)) / clampedTotal);
        return pct;
    }

    /**
     * Computes the display percent from byte or item counters.
     * Origin: ProgressManager.java:1279-1287 (percent).
     */
    public static int percentOf(long bytesDone, long bytesTotal, int itemsDone, int itemsTotal) {
        long total = bytesTotal;
        if (total > 0) {
            long done = Math.min(bytesDone, total);
            return clampPercent((int) ((done * 100.0d) / total));
        }
        if (itemsTotal > 0) return clampPercent((int) (itemsDone * 100L / itemsTotal));
        return 0;
    }

    /**
     * Clamps a percent value into the 0-100 range.
     * Origin: ProgressManager.java:1289-1291 (clampPercent).
     */
    public static int clampPercent(int pct) {
        return Math.min(100, Math.max(0, pct));
    }

    /**
     * Clamps a streamed item count to the declared total when the total is positive.
     * Origin: ProgressManager.java:925-927 (setItemsAtLeast clamp math).
     */
    public static int clampToTotal(int value, int total) {
        return total > 0 ? Math.min(value, total) : value;
    }

    /**
     * Weight of the newest sample in the exponential moving average.
     * Origin: ProgressManager.java:89-90 (SPEED_SMOOTHING).
     */
    public static final double SPEED_SMOOTHING = 0.45d;

    /**
     * Smooths one rate sample with an exponential moving average.
     * Origin: ProgressManager.java:1244-1247 (sampleRates EMA core).
     */
    public static double smoothRate(double prevRate, double instantRate) {
        return prevRate <= 0d ? instantRate
                : prevRate * (1d - SPEED_SMOOTHING) + instantRate * SPEED_SMOOTHING;
    }

    /**
     * Computes remaining seconds from a rate and caps an unreasonable ETA.
     * Origin: ProgressManager.java:1536-1540 + :1548-1551 (buildSpeedLine).
     */
    public static long etaSeconds(long remaining, double ratePerSec) {
        long eta = (long) (remaining / ratePerSec);
        // Cap unreasonable ETA (over 48 hours)
        if (eta > 172800L) eta = -1L;
        return eta;
    }

    /**
     * Formats a duration as seconds, minutes, or hours text.
     * Origin: ProgressManager.java:1572-1582 (formatEta).
     */
    public static String formatEta(long seconds) {
        if (seconds < 60) return seconds + "s";
        if (seconds < 3600) {
            long m = seconds / 60;
            long s = seconds % 60;
            return s == 0 ? m + "m" : m + "m " + s + "s";
        }
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        return m == 0 ? h + "h" : h + "h " + m + "m";
    }

    /**
     * Determinate byte bars use 10,000 steps for fine granularity without int overflow past 2 GB.
     * Origin: ProgressManager.java:91-92 (BYTE_BAR_SCALE).
     */
    public static final int BYTE_BAR_SCALE = 10000;

    /**
     * Maps a progress pair onto the byte-bar step scale.
     * Origin: ProgressManager.java:1335,:1383,:1654-1655 (bar targets).
     */
    public static int barUnits(long done, long total) {
        return (int) ((BYTE_BAR_SCALE * (double) done) / total);
    }

    /**
     * Shows paths relative to {@code displayBasePath} (prefixed with the directory name).
     * Origin: ProgressManager.java:1414-1430 (formatDisplayFile).
     */
    public static String formatDisplayFile(File shown, String displayBasePath) {
        String base = displayBasePath;
        if (!isBlank(base)) {
            String abs = shown.getAbsolutePath().replace('\\', '/');
            String normBase = base.replace('\\', '/');
            if (normBase.endsWith("/") && normBase.length() > 1) {
                normBase = normBase.substring(0, normBase.length() - 1);
            }
            String prefix = normBase + "/";
            if (abs.startsWith(prefix)) {
                String baseName = new File(normBase).getName();
                String rel = abs.substring(prefix.length());
                return baseName.isEmpty() ? rel : baseName + "/" + rel;
            }
        }
        return shown.getName();
    }

    /**
     * Returns true when the text is null or blank.
     * Origin: ProgressManager.java:1584-1586 (isBlank).
     */
    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}