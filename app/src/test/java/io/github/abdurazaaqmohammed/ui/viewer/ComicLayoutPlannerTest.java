package io.github.abdurazaaqmohammed.ui.viewer;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import io.github.abdu.ui.viewer.ComicLayoutPlanner;

/** Verifies the continuous-scroll row sizing rules. */
public class ComicLayoutPlannerTest {

    @Test
    public void portraitPageKeepsAspectRatioAtFullWidth() {
        // 800x1200 at 1080 wide -> 1620 tall
        assertEquals(1620, ComicLayoutPlanner.rowHeight(800, 1200, 1080, 1920));
    }

    @Test
    public void tallStripFlowsBeyondOneViewport() {
        // 1080x5400 at 1080 wide stays 5400 tall, under the 8x cap
        assertEquals(5400, ComicLayoutPlanner.rowHeight(1080, 5400, 1080, 1920));
    }

    @Test
    public void wideImageStaysShort() {
        // 4000x1000 at 1080 wide -> 270 tall
        assertEquals(270, ComicLayoutPlanner.rowHeight(4000, 1000, 1080, 1920));
    }

    @Test
    public void extremeStripIsClampedToSixtyFourViewports() {
        // 200x40000 at 1080 wide would be 216000 tall; cap at 64 * 1920
        assertEquals(1920 * ComicLayoutPlanner.MAX_VIEWPORTS_TALL,
                ComicLayoutPlanner.rowHeight(200, 40000, 1080, 1920));
    }

    @Test
    public void longWebtoonStripKeepsItsAspectRatio() {
        // 600x1500 at 2204 wide (landscape viewport 618) -> 5510 tall,
        // nine viewports: below the cap, so full width is preserved
        assertEquals(5510, ComicLayoutPlanner.rowHeight(600, 1500, 2204, 618));
    }

    @Test
    public void exactlyAtTheCapIsKept() {
        // 100x64000 at width 1000 -> 640000, capped at 64 * 1000
        assertEquals(64000, ComicLayoutPlanner.rowHeight(100, 64000, 1000, 1000));
    }

    @Test
    public void squareImageAtFullWidth() {
        assertEquals(1080, ComicLayoutPlanner.rowHeight(500, 500, 1080, 1920));
    }

    @Test
    public void unknownDimensionsFallBackToViewport() {
        assertEquals(1920, ComicLayoutPlanner.rowHeight(0, 0, 1080, 1920));
        assertEquals(1920, ComicLayoutPlanner.rowHeight(-4, 100, 1080, 1920));
        assertEquals(1920, ComicLayoutPlanner.rowHeight(100, -4, 1080, 1920));
    }

    @Test
    public void unmeasuredViewportBeforeLayoutFallsBackToHeight() {
        assertEquals(1920, ComicLayoutPlanner.rowHeight(800, 1200, 0, 1920));
        assertEquals(1, ComicLayoutPlanner.rowHeight(800, 1200, 0, 0));
    }

    @Test
    public void smallRatiosNeverCollapseToZero() {
        // 10000x1 at 1080 wide -> 0 by integer division, but at least 1 px
        assertEquals(1, ComicLayoutPlanner.rowHeight(10000, 1, 1080, 1920));
        // 3x4 at 5 wide -> 20/3 = 6 px
        assertEquals(6, ComicLayoutPlanner.rowHeight(3, 4, 5, 1));
    }

    @Test
    public void fitHeightMakesEveryRowOneViewport() {
        // Tall page, wide page and a webtoon strip all become one screen.
        assertEquals(1920, ComicLayoutPlanner.rowHeight(800, 1200, 1080, 1920, true));
        assertEquals(1920, ComicLayoutPlanner.rowHeight(4000, 1000, 1080, 1920, true));
        assertEquals(1920, ComicLayoutPlanner.rowHeight(1080, 5400, 1080, 1920, true));
    }

    @Test
    public void fitHeightIgnoresUnknownDimensions() {
        // Before a page is decoded there is no ratio to honour; the row is
        // still exactly one viewport so the snap behaviour stays predictable.
        assertEquals(1920, ComicLayoutPlanner.rowHeight(0, 0, 1080, 1920, true));
        assertEquals(1920, ComicLayoutPlanner.rowHeight(-4, 100, 1080, 1920, true));
        assertEquals(1920, ComicLayoutPlanner.rowHeight(800, 1200, 0, 1920, true));
    }

    @Test
    public void fitHeightNeverCollapsesToZero() {
        assertEquals(1, ComicLayoutPlanner.rowHeight(800, 1200, 1080, 0, true));
        assertEquals(1, ComicLayoutPlanner.rowHeight(800, 1200, 1080, -3, true));
    }

    @Test
    public void fourArgOverloadKeepsFitWidthBehaviour() {
        // Existing callers (and the paged layout) must not change meaning.
        assertEquals(ComicLayoutPlanner.rowHeight(800, 1200, 1080, 1920),
                ComicLayoutPlanner.rowHeight(800, 1200, 1080, 1920, false));
        assertEquals(1620, ComicLayoutPlanner.rowHeight(800, 1200, 1080, 1920, false));
    }
}
