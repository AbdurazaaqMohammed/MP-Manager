package io.github.abdu.ui.common.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.ui.common.widget.RowFadeTimeline;

public class RowFadeTimelineTest {

    private static final float EPS = 1e-4f;

    @Test
    public void firstVisibleRowStartsAtZeroAndFinishesAfterFadeDuration() {
        RowFadeTimeline timeline = new RowFadeTimeline();
        timeline.start(1_000L);

        assertTrue(timeline.isRunning());
        assertEquals(0f, timeline.alpha(0, 0, 1_000L), EPS);
        assertEquals(0.5f, timeline.alpha(0, 0, 1_000L + RowFadeTimeline.FADE_MS / 2), EPS);
        assertEquals(1f, timeline.alpha(0, 0, 1_000L + RowFadeTimeline.FADE_MS), EPS);
    }

    @Test
    public void subsequentRowsAreStaggeredOnFirstFrame() {
        RowFadeTimeline timeline = new RowFadeTimeline();
        timeline.start(2_000L);

        timeline.alpha(0, 0, 2_000L);
        assertEquals(0f, timeline.alpha(2, 2, 2_000L), EPS);
        long delayedStart = 2_000L + 2 * RowFadeTimeline.STEP_MS;
        assertEquals(0f, timeline.alpha(2, 2, delayedStart), EPS);
        assertEquals(0.5f, timeline.alpha(2, 2, delayedStart + RowFadeTimeline.FADE_MS / 2), EPS);
    }

    @Test
    public void lateRowUsesLateDelayInsteadOfScreenStagger() {
        RowFadeTimeline timeline = new RowFadeTimeline();
        timeline.start(3_000L);
        timeline.alpha(0, 0, 3_000L);
        timeline.endFrame(3_050L, true);
        long seenAt = 3_060L;
        long expectedStart = seenAt + RowFadeTimeline.LATE_DELAY_MS;
        assertEquals(0f, timeline.alpha(10, 5, seenAt), EPS);
        assertEquals(0f, timeline.alpha(10, 5, expectedStart), EPS);
        assertEquals(0.5f, timeline.alpha(10, 5, expectedStart + RowFadeTimeline.FADE_MS / 2), EPS);
    }

    @Test
    public void rowsArrivingAfterArmWindowDoNotAnimate() {
        RowFadeTimeline timeline = new RowFadeTimeline();
        timeline.start(4_000L);
        long lateNow = 4_000L + RowFadeTimeline.ARM_WINDOW_MS + 1;
        assertEquals(1f, timeline.alpha(20, 5, lateNow), EPS);
    }

    @Test
    public void endFrameCancelsIdleTimelineAfterArmWindow() {
        RowFadeTimeline timeline = new RowFadeTimeline();
        timeline.start(5_000L);
        timeline.endFrame(5_000L + RowFadeTimeline.ARM_WINDOW_MS + 1, false);
        assertFalse(timeline.isRunning());
        assertEquals(1f, timeline.alpha(0, 0, 5_100L), EPS);
    }

    @Test
    public void cancelStopsTimelineAndResetsPositions() {
        RowFadeTimeline timeline = new RowFadeTimeline();
        timeline.start(6_000L);
        timeline.cancel();
        assertFalse(timeline.isRunning());
        assertEquals(1f, timeline.alpha(0, 0, 6_050L), EPS);

        timeline.start(7_000L);
        assertEquals(0f, timeline.alpha(0, 0, 7_000L), EPS);
    }
}
