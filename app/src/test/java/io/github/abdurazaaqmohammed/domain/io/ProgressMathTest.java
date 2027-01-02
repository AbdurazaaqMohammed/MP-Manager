package io.github.abdurazaaqmohammed.domain.io;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.File;
import io.github.abdu.domain.io.ProgressMath;

/**
 * Ported from cards/UTIL89.md UTIL-8a case list (20 cases).
 * Case 19 carries the CORRECTION: the body prefixes the directory name.
 */
public class ProgressMathTest {

    @Test
    public void logInjectionScan() {
        assertEquals(33, ProgressMath.scaledPercent(50, 200, 15, 90));
    }

    @Test
    public void clampsOverTotal() {
        assertEquals(20, ProgressMath.scaledPercent(300, 200, 0, 20));
    }

    @Test
    public void zeroTotalClampedToOne() {
        assertEquals(20, ProgressMath.scaledPercent(5, 0, 0, 20));
    }

    @Test
    public void bytesPath() {
        assertEquals(100, ProgressMath.percentOf(8100000L, 8100000L, 0, 0));
    }

    @Test
    public void itemsPath() {
        assertEquals(42, ProgressMath.percentOf(0L, -1L, 128, 300));
    }

    @Test
    public void bytesClampedAtDone() {
        assertEquals(100, ProgressMath.percentOf(9000000L, 8100000L, 0, 0));
    }

    @Test
    public void clampsWhenTotalPositive() {
        assertEquals(3, ProgressMath.clampToTotal(5, 3));
    }

    @Test
    public void passthroughWhenTotalZero() {
        assertEquals(5, ProgressMath.clampToTotal(5, 0));
    }

    @Test
    public void firstSampleSeeds() {
        assertEquals(640.0, ProgressMath.smoothRate(0.0, 640.0), 0.0);
    }

    @Test
    public void emaWeight045() {
        assertEquals(145.0, ProgressMath.smoothRate(100.0, 200.0), 0.0);
    }

    @Test
    public void bytesEta() {
        assertEquals(2L, ProgressMath.etaSeconds(2048L, 1024.0));
    }

    @Test
    public void cappedOver48h() {
        assertEquals(-1L, ProgressMath.etaSeconds(5000000L, 20.0));
    }

    @Test
    public void seconds() {
        assertEquals("45s", ProgressMath.formatEta(45L));
    }

    @Test
    public void minutes() {
        assertEquals("1m 30s", ProgressMath.formatEta(90L));
    }

    @Test
    public void hours() {
        assertEquals("1h", ProgressMath.formatEta(3600L));
    }

    @Test
    public void hoursMinutes() {
        assertEquals("1h 1m", ProgressMath.formatEta(3661L));
    }

    @Test
    public void fullAndEmpty() {
        assertEquals(10000, ProgressMath.barUnits(8100000L, 8100000L));
        assertEquals(0, ProgressMath.barUnits(0L, 8100000L));
    }

    @Test
    public void halfOfTwoGb() {
        assertEquals(5000, ProgressMath.barUnits(1000000000L, 2000000000L));
    }

    @Test
    public void relativeUnderBase() {
        assertEquals("Download/sub/a.zip",
                ProgressMath.formatDisplayFile(new File("/sdcard/Download/sub/a.zip"), "/sdcard/Download"));
    }

    @Test
    public void outsideBaseFallsBackToName() {
        assertEquals("a.zip",
                ProgressMath.formatDisplayFile(new File("/sdcard/DCIM/a.zip"), "/sdcard/Download"));
    }
}