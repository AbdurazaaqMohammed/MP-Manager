package io.github.abdurazaaqmohammed.domain.files;

public final class SplitPresetRules {

    public static final SplitPresetRules defaultInstance = new SplitPresetRules();

    private SplitPresetRules() {
    }

    public SplitPreset findDefaultPreset(long fileLen) {
        if (fileLen <= 50L * 1024 * 1024) return SplitPreset.DISCORD;
        if (fileLen <= 200L * 1024 * 1024) return SplitPreset.EMAIL;
        if (fileLen <= 500L * 1024 * 1024) return SplitPreset.MB_50;
        if (fileLen <= 2000L * 1024 * 1024) return SplitPreset.MB_100;
        return SplitPreset.MB_250;
    }
}
