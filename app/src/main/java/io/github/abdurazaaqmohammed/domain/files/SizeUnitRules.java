package io.github.abdurazaaqmohammed.domain.files;

public final class SizeUnitRules {

    public static final SizeUnitRules defaultInstance = new SizeUnitRules();

    private SizeUnitRules() {
    }

    public SizeUnit bestSizeUnit(long bytes) {
        if (bytes <= 0L) return SizeUnit.KB;
        if (bytes % SizeUnit.GB.multiplier() == 0L) return SizeUnit.GB;
        if (bytes % SizeUnit.MB.multiplier() == 0L) return SizeUnit.MB;
        if (bytes % SizeUnit.KB.multiplier() == 0L) return SizeUnit.KB;
        return SizeUnit.B;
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
