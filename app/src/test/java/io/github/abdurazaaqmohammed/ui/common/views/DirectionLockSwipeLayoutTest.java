package io.github.abdurazaaqmohammed.ui.common.views;

import static io.github.abdurazaaqmohammed.ui.common.views.DirectionLockSwipeLayout.MODE_HORIZONTAL;
import static io.github.abdurazaaqmohammed.ui.common.views.DirectionLockSwipeLayout.MODE_UNDECIDED;
import static io.github.abdurazaaqmohammed.ui.common.views.DirectionLockSwipeLayout.MODE_VERTICAL;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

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
    public void slightlyDiagonalSwipeLocksHorizontal() {
        // The reported bug: a swipe with dx just above dy became a vertical scroll.
        assertEquals(MODE_HORIZONTAL, DirectionLockSwipeLayout.resolveAxis(30, 26, SLOP));
        assertEquals(MODE_HORIZONTAL, DirectionLockSwipeLayout.resolveAxis(30, 45, SLOP));
        assertEquals(MODE_HORIZONTAL, DirectionLockSwipeLayout.resolveAxis(30, 60, SLOP));
    }

    @Test
    public void clearVerticalMovementLocksVertical() {
        assertEquals(MODE_VERTICAL, DirectionLockSwipeLayout.resolveAxis(0, 60, SLOP));
        assertEquals(MODE_VERTICAL, DirectionLockSwipeLayout.resolveAxis(10, 60, SLOP));
        assertEquals(MODE_VERTICAL, DirectionLockSwipeLayout.resolveAxis(30, 61, SLOP));
    }

    @Test
    public void verticalNeedsTwoTouchSlops() {
        // One slop of vertical movement stays open for a horizontal turn.
        assertEquals(MODE_UNDECIDED, DirectionLockSwipeLayout.resolveAxis(0, 40, SLOP));
        assertEquals(MODE_VERTICAL, DirectionLockSwipeLayout.resolveAxis(0, 48, SLOP));
    }

    @Test
    public void ambiguousMovementStaysUndecided() {
        // Vertical passed the slop, but it is not clearly larger than horizontal.
        assertEquals(MODE_UNDECIDED, DirectionLockSwipeLayout.resolveAxis(15, 26, SLOP));
    }
}
