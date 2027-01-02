package io.github.abdu.ui.common.views;

import static io.github.abdu.ui.common.views.DirectionLockSwipeLayout.MODE_HORIZONTAL;
import static io.github.abdu.ui.common.views.DirectionLockSwipeLayout.MODE_UNDECIDED;
import static io.github.abdu.ui.common.views.DirectionLockSwipeLayout.MODE_VERTICAL;
import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.ui.common.views.DirectionLockSwipeLayout;

/** Tests the axis decision of DirectionLockSwipeLayout. */
public class DirectionLockSwipeLayoutTest {

    private static final int SLOP = 24;

    @Test
    public void smallMovementStaysUndecided() {
        assertEquals(MODE_UNDECIDED,
                DirectionLockSwipeLayout.resolveAxis(10, 10, SLOP));
    }

    @Test
    public void horizontalMovementLocksHorizontal() {
        assertEquals(MODE_HORIZONTAL, DirectionLockSwipeLayout.resolveAxis(40, 0, SLOP));
        assertEquals(MODE_HORIZONTAL, DirectionLockSwipeLayout.resolveAxis(-40, 5, SLOP));
    }

    @Test
    public void verticalFirstBeatsSlightlyDiagonalSwipe() {
        assertEquals(MODE_VERTICAL, DirectionLockSwipeLayout.resolveAxis(30, 30, SLOP));
        assertEquals(MODE_VERTICAL, DirectionLockSwipeLayout.resolveAxis(30, 45, SLOP));
        assertEquals(MODE_VERTICAL, DirectionLockSwipeLayout.resolveAxis(20, 26, SLOP));
    }

    @Test
    public void clearVerticalMovementLocksVertical() {
        assertEquals(MODE_VERTICAL, DirectionLockSwipeLayout.resolveAxis(0, 24, SLOP));
        assertEquals(MODE_VERTICAL, DirectionLockSwipeLayout.resolveAxis(10, 60, SLOP));
        assertEquals(MODE_VERTICAL, DirectionLockSwipeLayout.resolveAxis(30, 61, SLOP));
    }

    @Test
    public void horizontalNeedsDeliberateTravel() {
        // Below 1.5x slop (36px) or not clearly wider than vertical stays undecided.
        assertEquals(MODE_UNDECIDED, DirectionLockSwipeLayout.resolveAxis(30, 0, SLOP));
        assertEquals(MODE_UNDECIDED, DirectionLockSwipeLayout.resolveAxis(36, 24, SLOP));
        assertEquals(MODE_HORIZONTAL, DirectionLockSwipeLayout.resolveAxis(36, 23, SLOP));
    }

    @Test
    public void slightlyHorizontalUnderThresholdStaysUndecided() {
        assertEquals(MODE_UNDECIDED, DirectionLockSwipeLayout.resolveAxis(30, 26, SLOP));
    }
}
