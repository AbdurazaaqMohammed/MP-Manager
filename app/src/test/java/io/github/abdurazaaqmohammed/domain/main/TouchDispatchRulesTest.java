package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.main.TouchDispatchRules;

/** Branch and boundary coverage for {@link TouchDispatchRules}. */
public class TouchDispatchRulesTest {

    private final TouchDispatchRules rules = TouchDispatchRules.defaultInstance;

    // --- Action constants mirror the framework touch stream. ---

    @Test
    public void actionConstantsMatchTouchStream() {
        assertEquals(0, TouchDispatchRules.ACTION_DOWN);
        assertEquals(1, TouchDispatchRules.ACTION_UP);
        assertEquals(2, TouchDispatchRules.ACTION_MOVE);
        assertEquals(3, TouchDispatchRules.ACTION_CANCEL);
        assertEquals(5, TouchDispatchRules.ACTION_POINTER_DOWN);
    }

    // --- Edge guard threshold. ---

    @Test
    public void edgeGuardPxScalesWithDensity() {
        assertEquals(32, rules.edgeGuardPx(1.0f));
        assertEquals(64, rules.edgeGuardPx(2.0f));
        assertEquals(16, rules.edgeGuardPx(0.5f));
    }

    @Test
    public void edgeGuardRoundsHalfUp() {
        // 32 * 1.5 = 48 exactly; 32 * 1.02 = 32.64 -> 33.
        assertEquals(48, rules.edgeGuardPx(1.5f));
        assertEquals(33, rules.edgeGuardPx(1.02f));
    }

    // --- Interior band boundaries. ---

    @Test
    public void interiorXAcceptsBandEdges() {
        assertTrue(rules.isInteriorX(32f, 32, 1080));
        assertTrue(rules.isInteriorX(1048f, 32, 1080)); // screenWidth - edgeGuardPx
    }

    @Test
    public void interiorXRejectsOutsideBand() {
        assertFalse(rules.isInteriorX(31f, 32, 1080));
        assertFalse(rules.isInteriorX(1049f, 32, 1080));
        assertFalse(rules.isInteriorX(0f, 32, 1080));
    }

    // --- Pane rectangle containment. ---

    @Test
    public void insidePaneAcceptsInteriorPoint() {
        assertTrue(rules.isInsidePane(100f, 100f, 0f, 0f, 200f, 400f));
    }

    @Test
    public void insidePaneAcceptsLeftAndTopEdges() {
        assertTrue(rules.isInsidePane(0f, 100f, 0f, 0f, 200f, 400f));
        assertTrue(rules.isInsidePane(100f, 0f, 0f, 0f, 200f, 400f));
    }

    @Test
    public void insidePaneRejectsRightAndBottomEdges() {
        assertFalse(rules.isInsidePane(200f, 100f, 0f, 0f, 200f, 400f));
        assertFalse(rules.isInsidePane(100f, 400f, 0f, 0f, 200f, 400f));
    }

    @Test
    public void insidePaneRejectsOutsidePoint() {
        assertFalse(rules.isInsidePane(201f, 100f, 0f, 0f, 200f, 400f));
        assertFalse(rules.isInsidePane(-1f, 100f, 0f, 0f, 200f, 400f));
    }

    // --- Vertical swipe threshold. ---

    @Test
    public void verticalSwipeAcceptsDominantVerticalDrag() {
        assertTrue(rules.isVerticalSwipe(10f, 60f, 24f));
    }

    @Test
    public void verticalSwipeRejectsShortDrag() {
        assertFalse(rules.isVerticalSwipe(0f, 24f, 24f)); // dy == touchSlop
    }

    @Test
    public void verticalSwipeRejectsHorizontalDrag() {
        assertFalse(rules.isVerticalSwipe(60f, 10f, 24f));
    }

    @Test
    public void verticalSwipeRejectsDiagonalDrag() {
        assertFalse(rules.isVerticalSwipe(60f, 60f, 24f)); // dy == dx
    }

    // --- Move commit preconditions. ---

    @Test
    public void canCommitOnMoveAcceptsReadyGesture() {
        assertTrue(rules.canCommitOnMove(2, false, true));
    }

    @Test
    public void canCommitOnMoveRejectsUntouchedPane() {
        assertFalse(rules.canCommitOnMove(0, false, true));
    }

    @Test
    public void canCommitOnMoveRejectsSelectedGesture() {
        assertFalse(rules.canCommitOnMove(1, true, true));
    }

    @Test
    public void canCommitOnMoveRejectsOpenDrawers() {
        assertFalse(rules.canCommitOnMove(1, false, false));
    }

    // --- Pane switch check. ---

    @Test
    public void shouldSwitchPaneOnlyWhenPaneDiffers() {
        assertTrue(rules.shouldSwitchPane(1, 2));
        assertTrue(rules.shouldSwitchPane(0, 1));
        assertFalse(rules.shouldSwitchPane(2, 2));
    }

    // --- Reset actions. ---

    @Test
    public void resetActionsCoverCancelAndPointerDown() {
        assertTrue(rules.isResetAction(TouchDispatchRules.ACTION_CANCEL));
        assertTrue(rules.isResetAction(TouchDispatchRules.ACTION_POINTER_DOWN));
    }

    @Test
    public void nonResetActionsStayUntouched() {
        assertFalse(rules.isResetAction(TouchDispatchRules.ACTION_DOWN));
        assertFalse(rules.isResetAction(TouchDispatchRules.ACTION_MOVE));
        assertFalse(rules.isResetAction(TouchDispatchRules.ACTION_UP));
    }

    // --- Bookmarks drawer outside tap. ---

    @Test
    public void closesBookmarksDrawerOnOutsideDown() {
        assertTrue(rules.closesBookmarksDrawer(true, TouchDispatchRules.ACTION_DOWN,
                500f, 100f, 0f, 0f, 300f, 800f));
    }

    @Test
    public void keepsBookmarksDrawerOnInsideDown() {
        assertFalse(rules.closesBookmarksDrawer(true, TouchDispatchRules.ACTION_DOWN,
                100f, 100f, 0f, 0f, 300f, 800f));
    }

    @Test
    public void keepsBookmarksDrawerOnMoveOrClosedDrawer() {
        assertFalse(rules.closesBookmarksDrawer(true, TouchDispatchRules.ACTION_MOVE,
                500f, 100f, 0f, 0f, 300f, 800f));
        assertFalse(rules.closesBookmarksDrawer(false, TouchDispatchRules.ACTION_DOWN,
                500f, 100f, 0f, 0f, 300f, 800f));
    }

    // --- Up commit. ---

    @Test
    public void commitsPaneOnUpForUntouchedSelection() {
        assertTrue(rules.commitsPaneOnUp(1, false));
    }

    @Test
    public void skipsCommitOnUpWhenNoPaneOrAlreadySelected() {
        assertFalse(rules.commitsPaneOnUp(0, false));
        assertFalse(rules.commitsPaneOnUp(1, true));
    }

    // --- Down select composition. ---

    @Test
    public void selectsPaneOnDownRequiresClosedDrawersAndInteriorTouch() {
        assertTrue(rules.selectsPaneOnDown(true, true, 500f, 32, 1080));
        assertFalse(rules.selectsPaneOnDown(false, true, 500f, 32, 1080));
        assertFalse(rules.selectsPaneOnDown(true, false, 500f, 32, 1080));
        assertFalse(rules.selectsPaneOnDown(true, true, 10f, 32, 1080)); // bezel
    }
}