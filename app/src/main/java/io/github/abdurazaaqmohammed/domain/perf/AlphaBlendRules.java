package io.github.abdurazaaqmohammed.domain.perf;

public final class AlphaBlendRules {

    public static final AlphaBlendRules defaultInstance = new AlphaBlendRules();

    private AlphaBlendRules() {
    }

    public int applyAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
