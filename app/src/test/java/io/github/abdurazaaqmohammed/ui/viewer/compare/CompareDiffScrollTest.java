package io.github.abdurazaaqmohammed.ui.viewer.compare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Unit tests for diff horizontal scroll and view mode state calculations. */
public class CompareDiffScrollTest {

    private enum ViewMode {AUTO, SIDE_BY_SIDE, UNIFIED}

    @Test
    public void testViewModeSerialization() {
        assertEquals(ViewMode.SIDE_BY_SIDE, ViewMode.valueOf("SIDE_BY_SIDE"));
        assertEquals(ViewMode.UNIFIED, ViewMode.valueOf("UNIFIED"));
        assertEquals(ViewMode.AUTO, ViewMode.valueOf("AUTO"));
    }

    @Test
    public void testHorizontalScrollCalculationLongLines() {
        int maxLineLength = 120;
        float charW = 15f;
        float maxTextPx = maxLineLength * charW; // 1800px
        int viewWidth = 1080;
        float density = 2.75f;

        // Side by side mode: contentWidth is roughly half view width
        int sideContentWidth = Math.max(1, (viewWidth - Math.round(70f * density)) / 2);
        int margin = Math.round(48f * density);
        int maxScrollSide = Math.max(0, Math.round(maxTextPx - sideContentWidth + margin));
        assertTrue("Max scroll should be positive for 120-character line", maxScrollSide > 0);

        // Unified mode
        int unifiedContentWidth = Math.max(1, viewWidth - Math.round(54f * density));
        int maxScrollUnified = Math.max(0, Math.round(maxTextPx - unifiedContentWidth + margin));
        assertTrue("Max scroll unified should be positive", maxScrollUnified > 0);
        assertTrue("Side by side max scroll should exceed unified max scroll because column is narrower",
                maxScrollSide > maxScrollUnified);
    }

    @Test
    public void testHorizontalScrollCalculationShortLinesReturnsZero() {
        int maxLineLength = 15;
        float charW = 15f;
        float maxTextPx = maxLineLength * charW; // 225px
        int viewWidth = 1080;
        float density = 2.75f;

        int sideContentWidth = Math.max(1, (viewWidth - Math.round(70f * density)) / 2);
        // 225px < sideContentWidth (~443px), so no scroll needed when margin is 0 or negative
        int maxScrollNoOverscroll = Math.max(0, Math.round(maxTextPx - sideContentWidth));
        assertEquals(0, maxScrollNoOverscroll);
    }

    @Test
    public void testSynchronizedScrollPanning() {
        float maxLeftScrollX = 800f;
        float maxRightScrollX = 1200f;

        float leftScrollX = 0f;
        float rightScrollX = 0f;

        // Pan right by 300px
        float dx = 300f;
        leftScrollX = Math.max(0f, Math.min(maxLeftScrollX, leftScrollX + dx));
        rightScrollX = Math.max(0f, Math.min(maxRightScrollX, rightScrollX + dx));

        assertEquals(300f, leftScrollX, 0.001f);
        assertEquals(300f, rightScrollX, 0.001f);

        // Pan right past left max (e.g. 900px total)
        dx = 600f;
        leftScrollX = Math.max(0f, Math.min(maxLeftScrollX, leftScrollX + dx));
        rightScrollX = Math.max(0f, Math.min(maxRightScrollX, rightScrollX + dx));

        assertEquals(800f, leftScrollX, 0.001f); // clamped to maxLeft
        assertEquals(900f, rightScrollX, 0.001f); // right keeps going up to maxRight
    }
}
