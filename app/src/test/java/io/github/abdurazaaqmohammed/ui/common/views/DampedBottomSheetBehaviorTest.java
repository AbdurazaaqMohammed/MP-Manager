package io.github.abdurazaaqmohammed.ui.common.views;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.ui.common.views.DampedBottomSheetBehavior;

/** Tests the pure resistance helpers of DampedBottomSheetBehavior. */
public class DampedBottomSheetBehaviorTest {

    @Test
    public void dampedOffsetWaitsForStartDistance() {
        assertEquals(0, DampedBottomSheetBehavior.dampedOffset(0f, 120f, 0.4f));
        assertEquals(0, DampedBottomSheetBehavior.dampedOffset(120f, 120f, 0.4f));
    }

    @Test
    public void dampedOffsetMovesAtReducedRatioAfterStart() {
        assertEquals(40, DampedBottomSheetBehavior.dampedOffset(220f, 120f, 0.4f));
        assertEquals(100, DampedBottomSheetBehavior.dampedOffset(370f, 120f, 0.4f));
    }

    @Test
    public void hideRequiresMovedFraction() {
        assertFalse(DampedBottomSheetBehavior.shouldHideAfterDrag(0, 800, 0.22f));
        assertFalse(DampedBottomSheetBehavior.shouldHideAfterDrag(143, 800, 0.18f));
        assertTrue(DampedBottomSheetBehavior.shouldHideAfterDrag(144, 800, 0.18f));
        assertFalse(DampedBottomSheetBehavior.shouldHideAfterDrag(200, 0, 0.18f));
    }
}
