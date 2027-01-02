package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.main.TouchDispatchRules;

/**
 * Behavior contract for {@link TouchDispatchRules}.
 *
 * <p>These tests state the contract in domain language only. They do not
 * restate implementation details. A logic author can read each method and
 * know what pane touch dispatch promises.</p>
 */
public class TouchDispatchRulesBehaviorTest {

    private final TouchDispatchRules rules = TouchDispatchRules.defaultInstance;

    /**
     * Contract: the edge guard band scales with screen density.
     * The guard is a round number of dp at any density.
     */
    @Test
    public void edgeGuardBandFollowsScreenDensity() {
        assertEquals(32, rules.edgeGuardPx(1.0f));
        assertEquals(64, rules.edgeGuardPx(2.0f));
        assertEquals(16, rules.edgeGuardPx(0.5f));
        assertEquals(48, rules.edgeGuardPx(1.5f));
    }

    /**
     * Contract: the interior band has closed boundaries.
     * Touches exactly on the guard line belong to the interior.
     * Touches one pixel beyond belong to the bezel.
     */
    @Test
    public void interiorBandBelongsToItsGuardLines() {
        assertTrue(rules.isInteriorX(32f, 32, 1080));
        assertTrue(rules.isInteriorX(1048f, 32, 1080));
        assertFalse(rules.isInteriorX(31f, 32, 1080));
        assertFalse(rules.isInteriorX(1049f, 32, 1080));
    }

    /**
     * Contract: a pane rectangle is half open.
     * The left and top edges belong to the pane.
     * The right and bottom edges belong to the next pane or the background.
     */
    @Test
    public void paneRectangleClaimsLeftAndTopEdgesOnly() {
        assertTrue(rules.isInsidePane(0f, 100f, 0f, 0f, 200f, 400f));
        assertTrue(rules.isInsidePane(100f, 0f, 0f, 0f, 200f, 400f));
        assertFalse(rules.isInsidePane(200f, 100f, 0f, 0f, 200f, 400f));
        assertFalse(rules.isInsidePane(100f, 400f, 0f, 0f, 200f, 400f));
    }

    /**
     * Contract: a vertical swipe must clear two bars at once.
     * The drag must pass the touch slop, and the vertical travel must
     * exceed the horizontal travel. Equal travel means a diagonal, not
     * a swipe.
     */
    @Test
    public void verticalSwipeNeedsSlopAndVerticalDominance() {
        assertTrue(rules.isVerticalSwipe(10f, 60f, 24f));
        assertFalse(rules.isVerticalSwipe(0f, 24f, 24f));
        assertFalse(rules.isVerticalSwipe(60f, 60f, 24f));
        assertFalse(rules.isVerticalSwipe(60f, 10f, 24f));
    }

    /**
     * Contract: a press selects a pane only when three conditions hold
     * together: all drawers are closed, the press lands inside the pane,
     * and the press stays inside the interior band. A press on the pane
     * edge guard does not select.
     */
    @Test
    public void panePressSelectsOnlyInsideBandWithClosedDrawers() {
        assertTrue(rules.selectsPaneOnDown(true, true, 500f, 32, 1080));
        assertFalse(rules.selectsPaneOnDown(true, true, 10f, 32, 1080));
        assertFalse(rules.selectsPaneOnDown(false, true, 500f, 32, 1080));
        assertFalse(rules.selectsPaneOnDown(true, false, 500f, 32, 1080));
    }
}
