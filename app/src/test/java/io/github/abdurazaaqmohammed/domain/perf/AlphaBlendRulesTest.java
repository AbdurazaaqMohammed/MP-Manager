package io.github.abdurazaaqmohammed.domain.perf;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AlphaBlendRulesTest {
    private final AlphaBlendRules r = AlphaBlendRules.defaultInstance;

    @Test
    public void alphaBits() {
        for (int a : new int[]{0, 128, 255, 256, -1}) {
            int expected = (0 & 0x00FFFFFF) | ((a & 0xFF) << 24);
            assertEquals(expected, r.applyAlpha(0, a));
        }
    }

    @Test
    public void rgbPreserved() {
        int c = 0x11223344;
        for (int a : new int[]{0, 1, 128, 255, -1}) {
            int expected = (c & 0x00FFFFFF) | ((a & 0xFF) << 24);
            assertEquals(expected, r.applyAlpha(c, a));
        }
    }
}
