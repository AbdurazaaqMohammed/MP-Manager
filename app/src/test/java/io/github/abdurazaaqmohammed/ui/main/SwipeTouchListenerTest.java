package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Guards the swipe-to-select confirmation distance. Regression under review:
 * deriving the threshold from the quarter-row cap alone (0.8 x cap) made it
 * grow with row width, so wide rows (landscape, tablets) needed a drag far
 * beyond any reasonable swipe before selection confirmed. The absolute
 * 0.75 x 60dp distance must govern there; only a pane too narrow for that
 * distance to fit under its cap confirms earlier, at 80% of the cap.
 */
public class SwipeTouchListenerTest {

    private static final float CONFIRM_PX = 60f;
    private static final float DELTA = 0.001f;

    @Test
    public void rowTapOnlySwitchesPaneWhenInactive() {
        assertTrue(SwipeTouchListener.shouldSelectPane(1, 2));
        assertTrue(SwipeTouchListener.shouldSelectPane(2, 1));
        assertFalse(SwipeTouchListener.shouldSelectPane(1, 1));
        assertFalse(SwipeTouchListener.shouldSelectPane(2, 2));
    }

    @Test
    public void wideRowKeepsAbsoluteConfirmDistance() {
        // 800dp row: cap is 200dp, 0.8 x cap would be 160dp of translation
        // (a ~393dp finger drag through the rubber band) - unreachable.
        assertEquals(45f, SwipeTouchListener.confirmThresholdPx(CONFIRM_PX, 200f), DELTA);
    }

    @Test
    public void phoneRowKeepsAbsoluteConfirmDistance() {
        // 360dp row: cap is 90dp, 0.8 x cap would raise the threshold to 72dp.
        assertEquals(45f, SwipeTouchListener.confirmThresholdPx(CONFIRM_PX, 90f), DELTA);
    }

    @Test
    public void narrowPaneConfirmsBeforeItsCap() {
        // 180dp pane: cap is 45dp, so the 45dp absolute distance is only
        // reachable exactly at the cap; confirm at 80% of cap instead.
        assertEquals(36f, SwipeTouchListener.confirmThresholdPx(CONFIRM_PX, 45f), DELTA);
    }

    @Test
    public void veryNarrowPaneScalesWithCap() {
        assertEquals(16f, SwipeTouchListener.confirmThresholdPx(CONFIRM_PX, 20f), DELTA);
    }
}
