package io.github.abdurazaaqmohammed.domain.perf2;

public final class SizeUnitRules {

    public static final SizeUnitRules defaultInstance = new SizeUnitRules();

    private SizeUnitRules() {
    }

    public int bestSizeUnitIndex(long bytes) {
        if (bytes <= 0L) return 1;
        if (bytes % (1024L * 1024L * 1024L) == 0L) return 3;
        if (bytes % (1024L * 1024L) == 0L) return 2;
        if (bytes % 1024L == 0L) return 1;
        return 0;
    }

    public long parseUnitSize(String text, long mult) {
        try {
            double v = Double.parseDouble(text);
            if (v < 0 || Double.isNaN(v) || Double.isInfinite(v)) return -1L;
            double scaled = v * mult;
            if (scaled > Long.MAX_VALUE) return -1L;
            return Math.round(scaled);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }
}
