package io.github.abdurazaaqmohammed.domain.image;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ImageMathRulesTest {

    @Test
    public void testAspectRatioSquare() {
        assertEquals(1f, ImageMathRules.defaultInstance.aspectRatio(100, 100), 0.0001f);
    }

    @Test
    public void testAspectRatioLandscapeAndPortrait() {
        assertEquals(2f, ImageMathRules.defaultInstance.aspectRatio(200, 100), 0.0001f);
        assertEquals(0.5f, ImageMathRules.defaultInstance.aspectRatio(100, 200), 0.0001f);
    }

    @Test
    public void testAspectRatioZeroAndNegative() {
        assertEquals(1f, ImageMathRules.defaultInstance.aspectRatio(100, 0), 0.0001f);
        assertEquals(1f, ImageMathRules.defaultInstance.aspectRatio(100, -50), 0.0001f);
    }

    @Test
    public void testAspectRatioFromParsedValues() {
        // Source lines 497, 536-540: parsed preset 4f/3f stored as width 4, height 3.
        assertEquals(4f / 3f, ImageMathRules.defaultInstance.aspectRatio(4, 3), 0.0001f);
        assertEquals(16f / 9f, ImageMathRules.defaultInstance.aspectRatio(16, 9), 0.0001f);
    }

    @Test
    public void testHeightFromWidthValid() {
        // Source lines 559-560: Math.round(wVal / ratio).
        assertEquals(50, ImageMathRules.defaultInstance.heightFromWidth(100, 2f));
        assertEquals(75, ImageMathRules.defaultInstance.heightFromWidth(100, 4f / 3f));
    }
}
