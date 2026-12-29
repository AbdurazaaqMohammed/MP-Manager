package io.github.abdurazaaqmohammed.domain.files;

public enum SizeUnit {
    B(1L),
    KB(1024L),
    MB(1024L * 1024L),
    GB(1024L * 1024L * 1024L);

    private final long multiplier;

    SizeUnit(long multiplier) {
        this.multiplier = multiplier;
    }

    public long multiplier() {
        return multiplier;
    }

    public static int indexOf(SizeUnit[] values, SizeUnit target) {
        if (values != null && target != null) {
            for (int i = 0; i < values.length; i++) {
                if (values[i] == target) return i;
            }
        }
        return 0;
    }
}
