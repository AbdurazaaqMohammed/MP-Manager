package io.github.abdurazaaqmohammed.ui.viewer;

import org.junit.Test;
import io.github.abdurazaaqmohammed.ui.player.media.PipSupport;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Verifies the picture-in-picture gating and aspect-ratio rules. */
public class PipSupportTest {

    @Test
    public void requiresApi26AndTheDeviceFeature() {
        assertFalse(PipSupport.isSupported(25, true));
        assertTrue(PipSupport.isSupported(26, true));
        assertTrue(PipSupport.isSupported(35, true));
        assertFalse(PipSupport.isSupported(35, false));
    }

    @Test
    public void landscapeVideoReducesToSixteenByNine() {
        assertArrayEquals(new int[]{16, 9}, PipSupport.aspectRatio(1920, 1080));
        assertArrayEquals(new int[]{16, 9}, PipSupport.aspectRatio(1280, 720));
    }

    @Test
    public void portraitVideoReducesToNineBySixteen() {
        assertArrayEquals(new int[]{9, 16}, PipSupport.aspectRatio(1080, 1920));
    }

    @Test
    public void squareVideoStaysSquare() {
        assertArrayEquals(new int[]{1, 1}, PipSupport.aspectRatio(500, 500));
    }

    @Test
    public void veryTallVideoIsClampedIntoTheAcceptedRange() {
        // 600:1500 is 0.4, below the platform's 1/2.39 lower bound
        int[] aspect = PipSupport.aspectRatio(600, 1500);
        assertArrayEquals(new int[]{21, 50}, aspect);
        assertTrue(PipSupport.ratio(aspect) >= PipSupport.MIN_RATIO);
    }

    @Test
    public void ultraWideVideoIsClampedIntoTheAcceptedRange() {
        // 10000:1000 is 10, above the platform's 2.39 upper bound
        int[] aspect = PipSupport.aspectRatio(10000, 1000);
        assertArrayEquals(new int[]{119, 50}, aspect);
        assertTrue(PipSupport.ratio(aspect) <= PipSupport.MAX_RATIO);
    }

    @Test
    public void unknownDimensionsFallBackToSixteenByNine() {
        assertArrayEquals(new int[]{16, 9}, PipSupport.aspectRatio(0, 1080));
        assertArrayEquals(new int[]{16, 9}, PipSupport.aspectRatio(1920, 0));
        assertArrayEquals(new int[]{16, 9}, PipSupport.aspectRatio(-4, -9));
    }

    @Test
    public void everyResultStaysInsideThePlatformRange() {
        int[][] samples = {
                {1, 1}, {3, 4}, {4, 3}, {9, 16}, {16, 9},
                {1, 100}, {100, 1}, {600, 1500}, {1080, 2340}
        };
        for (int[] sample : samples) {
            int[] aspect = PipSupport.aspectRatio(sample[0], sample[1]);
            double ratio = PipSupport.ratio(aspect);
            assertTrue("ratio for " + sample[0] + "x" + sample[1],
                    ratio >= PipSupport.MIN_RATIO - 1e-9);
            assertTrue("ratio for " + sample[0] + "x" + sample[1],
                    ratio <= PipSupport.MAX_RATIO + 1e-9);
        }
    }

    @Test
    public void ratioOfInvalidPairFallsBack() {
        assertEquals(16.0 / 9.0, PipSupport.ratio(null), 1e-9);
        assertEquals(16.0 / 9.0, PipSupport.ratio(new int[]{0, 9}), 1e-9);
    }
}
