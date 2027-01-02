package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.OverlayWaveSmali;

/** Bake tests SE.md card 3 test cases 4,5. Mirrors OverlaySmaliAuditTest.java:265-270. */
public class OverlayWaveSmaliTest {
    private static final String RGB = "Lcom/example/TestActivity$mpRgb;";
    private static final String TICK = "Lcom/example/TestActivity$mpRgbTick;";

    @Test
    public void wave_rgb_labels() {
        String smali = OverlayWaveSmali.waveRgbSmali(RGB, TICK);
        assertTrue(smali, smali.contains(":mp_rgb_custom"));
        assertTrue(smali, smali.contains(":mp_rgb_seven"));
        assertTrue(smali, smali.contains(":mp_rgb_grad"));
        assertTrue(smali, smali.contains("colors:[I"));
        assertTrue(smali, smali.contains("durationMs:J"));
    }

    @Test
    public void wave_tick_class() {
        String smali = OverlayWaveSmali.waveTickSmali(TICK, RGB);
        assertTrue(smali, smali.contains("onAnimationUpdate"));
        assertTrue(smali, smali.contains("iput v1, v0, " + RGB + "->offset:F"));
        assertTrue(smali, smali.contains("invalidateSelf()V"));
    }
}