package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.main.BottomBarGestureRules;

public class BottomBarGestureRulesTest {

    private static final BottomBarGestureRules RULES = BottomBarGestureRules.defaultInstance;

    @Test
    public void horizontalDominantWhenAbsDxLarger() {
        Assert.assertTrue(RULES.isHorizontalDominant(30f, 10f));
        Assert.assertTrue(RULES.isHorizontalDominant(-30f, -10f));
    }

    @Test
    public void notHorizontalDominantWhenEqualOrSmaller() {
        Assert.assertFalse(RULES.isHorizontalDominant(10f, 10f));
        Assert.assertFalse(RULES.isHorizontalDominant(5f, 40f));
        Assert.assertFalse(RULES.isHorizontalDominant(-5f, -40f));
    }

    @Test
    public void scrollDirectionLeftIsOne() {
        Assert.assertEquals(1, RULES.horizontalScrollDirection(-20f));
    }

    @Test
    public void scrollDirectionRightOrZeroIsMinusOne() {
        Assert.assertEquals(-1, RULES.horizontalScrollDirection(20f));
        Assert.assertEquals(-1, RULES.horizontalScrollDirection(0f));
    }

    @Test
    public void horizontalThresholdBoundaryIsInclusive() {
        Assert.assertTrue(RULES.meetsHorizontalThreshold(22f, 22f));
        Assert.assertFalse(RULES.meetsHorizontalThreshold(21.9f, 22f));
    }

    @Test
    public void horizontalThresholdUsesAbsoluteValue() {
        Assert.assertTrue(RULES.meetsHorizontalThreshold(-22f, 22f));
        Assert.assertFalse(RULES.meetsHorizontalThreshold(-21.9f, 22f));
    }

    @Test
    public void openRightDrawerInLtr() {
        Assert.assertFalse(RULES.shouldOpenRightDrawer(10f, false));
        Assert.assertTrue(RULES.shouldOpenRightDrawer(-10f, false));
    }

    @Test
    public void openRightDrawerInRtl() {
        Assert.assertTrue(RULES.shouldOpenRightDrawer(10f, true));
        Assert.assertFalse(RULES.shouldOpenRightDrawer(-10f, true));
    }

    @Test
    public void verticalBookmarkDragThresholdIsInclusive() {
        Assert.assertTrue(RULES.isVerticalBookmarkDrag(40f, 10f, 40f));
        Assert.assertFalse(RULES.isVerticalBookmarkDrag(39.9f, 10f, 40f));
    }

    @Test
    public void verticalBookmarkDragNeedsVerticalDominance() {
        Assert.assertFalse(RULES.isVerticalBookmarkDrag(50f, 50f, 40f));
        Assert.assertFalse(RULES.isVerticalBookmarkDrag(50f, 51f, 40f));
        Assert.assertTrue(RULES.isVerticalBookmarkDrag(50f, 49f, 40f));
    }

    @Test
    public void flingVelocityBoundaryIsExclusive() {
        Assert.assertFalse(RULES.meetsFlingVelocity(150f));
        Assert.assertTrue(RULES.meetsFlingVelocity(151f));
        Assert.assertTrue(RULES.meetsFlingVelocity(-151f));
        Assert.assertFalse(RULES.meetsFlingVelocity(-150f));
    }

    @Test
    public void horizontalFlingNeedsDistanceAndVelocity() {
        Assert.assertTrue(RULES.isHorizontalFling(14f, 151f, 14f));
        Assert.assertFalse(RULES.isHorizontalFling(14f, 150f, 14f));
        Assert.assertFalse(RULES.isHorizontalFling(13.9f, 200f, 14f));
        Assert.assertTrue(RULES.isHorizontalFling(-14f, -200f, 14f));
    }

    @Test
    public void verticalFlingMustBeUpwardAndFast() {
        Assert.assertTrue(RULES.isVerticalFling(40f, -151f, 40f));
        Assert.assertFalse(RULES.isVerticalFling(40f, -150f, 40f));
        Assert.assertFalse(RULES.isVerticalFling(39.9f, -200f, 40f));
        Assert.assertFalse(RULES.isVerticalFling(40f, 151f, 40f));
    }

    @Test
    public void touchSlopBoundaryIsExclusive() {
        Assert.assertFalse(RULES.exceedsTouchSlop(8f, 0f, 8f));
        Assert.assertTrue(RULES.exceedsTouchSlop(9f, 0f, 8f));
        Assert.assertTrue(RULES.exceedsTouchSlop(-9f, 0f, 8f));
        Assert.assertFalse(RULES.exceedsTouchSlop(0f, 0f, 8f));
    }
}
