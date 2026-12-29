package io.github.abdurazaaqmohammed.domain.perf2;

public final class SplitPresetRules {

    public static final SplitPresetRules defaultInstance = new SplitPresetRules();

    private SplitPresetRules() {
    }

    public int findDefaultPreset(long fileLen) {
        if (fileLen <= 50L * 1024 * 1024) return 0;
        if (fileLen <= 200L * 1024 * 1024) return 1;
        if (fileLen <= 500L * 1024 * 1024) return 2;
        if (fileLen <= 2000L * 1024 * 1024) return 3;
        return 4;
    }
}
