package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.main.BottomBarGestureRules;

/**
 * Behavior tests for {@link BottomBarGestureRules}.
 *
 * <p>Each test names one gesture outcome. The tests describe the decisions
 * that the bottom-bar gesture flow makes, not the expressions inside them.</p>
 */
public class BottomBarGestureRulesBehaviorTest {

    private static final BottomBarGestureRules RULES = BottomBarGestureRules.defaultInstance;

    /** A finger path that stays closer to the horizontal axis. */
    private static final float SIDEWAYS_DX = 60f;
    private static final float SIDEWAYS_DY = 25f;

    @Test
    public void mostlySidewaysDiagonalSwipeIsHorizontal() {
        Assert.assertTrue(RULES.isHorizontalDominant(SIDEWAYS_DX, SIDEWAYS_DY));
        Assert.assertTrue(RULES.isHorizontalDominant(-SIDEWAYS_DX, -SIDEWAYS_DY));

        // A 45-degree path ties, so the horizontal side loses.
        Assert.assertFalse(RULES.isHorizontalDominant(30f, 30f));

        // A mostly vertical path belongs to the scroll view.
        Assert.assertFalse(RULES.isHorizontalDominant(8f, 40f));
    }

    @Test
    public void swipeExactlyAtDrawerThresholdStillQualifies() {
        float threshold = BottomBarGestureRules.HORIZONTAL_THRESHOLD_DP;

        // Exactly 22 dp counts. One tenth below does not.
        Assert.assertTrue(RULES.meetsHorizontalThreshold(threshold, threshold));
        Assert.assertFalse(RULES.meetsHorizontalThreshold(threshold - 0.1f, threshold));

        // The check reads distance, so the left swipe also counts.
        Assert.assertTrue(RULES.meetsHorizontalThreshold(-threshold, threshold));
    }

    @Test
    public void flingAtExactMinimumSpeedDoesNotQualify() {
        float minimum = BottomBarGestureRules.FLING_MIN_VELOCITY;

        // The speed check is exclusive. A value at the boundary fails.
        Assert.assertFalse(RULES.meetsFlingVelocity(minimum));
        Assert.assertFalse(RULES.meetsFlingVelocity(-minimum));

        // One unit above the boundary passes in both directions.
        Assert.assertTrue(RULES.meetsFlingVelocity(minimum + 1f));
        Assert.assertTrue(RULES.meetsFlingVelocity(-(minimum + 1f)));
    }

    @Test
    public void horizontalFlingNeedsBothDistanceAndSpeed() {
        float threshold = BottomBarGestureRules.FLING_THRESHOLD_DP;

        // A fast flick that travels too little does not open a drawer.
        Assert.assertFalse(RULES.isHorizontalFling(threshold - 0.1f, 400f, threshold));

        // A long drag with a slow release does not open a drawer.
        Assert.assertFalse(RULES.isHorizontalFling(threshold, 150f, threshold));

        // Both values pass together. Either direction works.
        Assert.assertTrue(RULES.isHorizontalFling(threshold, 400f, threshold));
        Assert.assertTrue(RULES.isHorizontalFling(-threshold, -400f, threshold));
    }

    @Test
    public void bookmarkDrawerNeedsUpwardDragThatStaysVertical() {
        float threshold = BottomBarGestureRules.VERTICAL_THRESHOLD_DP;

        // The drag must reach 40 dp and stay more vertical than sideways.
        Assert.assertTrue(RULES.isVerticalBookmarkDrag(threshold, 10f, threshold));
        Assert.assertFalse(RULES.isVerticalBookmarkDrag(threshold - 0.1f, 10f, threshold));
        Assert.assertFalse(RULES.isVerticalBookmarkDrag(threshold, threshold, threshold));

        // A downward path has a negative dy, so it fails the threshold.
        Assert.assertFalse(RULES.isVerticalBookmarkDrag(-threshold, 10f, threshold));

        // The fling variant wants the same distance plus a fast upward release.
        Assert.assertTrue(RULES.isVerticalFling(threshold, -400f, threshold));
        Assert.assertFalse(RULES.isVerticalFling(threshold, 400f, threshold));
        Assert.assertFalse(RULES.isVerticalFling(threshold, -150f, threshold));
    }
}