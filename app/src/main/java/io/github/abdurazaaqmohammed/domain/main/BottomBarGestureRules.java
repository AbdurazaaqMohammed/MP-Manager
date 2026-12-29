package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure numeric rules for bottom-bar drawer gestures.
 *
 * <p>Source: MainActivity.setupBottomBarGestures, lines 2358-2486.</p>
 *
 * <p>Callers pass displacement, velocity, and threshold values in as float
 * parameters. The class uses no external types, so it stays platform independent.
 * Store the dp constants below, multiply them by the display density, and
 * pass the pixel result to the check methods.</p>
 */
public final class BottomBarGestureRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final BottomBarGestureRules defaultInstance = new BottomBarGestureRules();

    /** Horizontal drawer-swipe threshold in dp. */
    public static final float HORIZONTAL_THRESHOLD_DP = 22f;
    /** Horizontal fling distance threshold in dp. */
    public static final float FLING_THRESHOLD_DP = 14f;
    /** Vertical drag threshold in dp. */
    public static final float VERTICAL_THRESHOLD_DP = 40f;
    /** Minimum fling velocity magnitude in px per second. */
    public static final float FLING_MIN_VELOCITY = 150f;

    private BottomBarGestureRules() {
        // no instances
    }

    /**
     * Decide which axis dominates the movement.
     *
     * @param dx horizontal displacement from the anchor point
     * @param dy vertical displacement from the anchor point
     * @return true when the horizontal axis dominates
     */
    public boolean isHorizontalDominant(float dx, float dy) {
        return Math.abs(dx) > Math.abs(dy);
    }

    /**
     * Map horizontal movement to a bottom-bar scroll direction.
     *
     * @param dx horizontal displacement from the anchor point
     * @return 1 when the finger moves left, -1 otherwise
     */
    public int horizontalScrollDirection(float dx) {
        return dx < 0f ? 1 : -1;
    }

    /**
     * Check the horizontal drawer-swipe distance.
     *
     * @param dx        horizontal displacement from the anchor point
     * @param threshold horizontal threshold in pixels
     * @return true when the swipe distance meets the threshold
     */
    public boolean meetsHorizontalThreshold(float dx, float threshold) {
        return Math.abs(dx) >= threshold;
    }

    /**
     * Decide which drawer opens on a horizontal swipe.
     *
     * @param dx  horizontal displacement from the anchor point
     * @param rtl true when the layout direction is right-to-left
     * @return true for the right menu drawer, false for the sidebar drawer
     */
    public boolean shouldOpenRightDrawer(float dx, boolean rtl) {
        return rtl ? dx > 0f : dx < 0f;
    }

    /**
     * Check the vertical drag that opens the bookmarks drawer.
     *
     * @param dy        upward vertical displacement from the touch-down point
     * @param absDx     absolute horizontal displacement from the touch-down point
     * @param threshold vertical threshold in pixels
     * @return true when the drag is vertical enough
     */
    public boolean isVerticalBookmarkDrag(float dy, float absDx, float threshold) {
        return dy >= threshold && dy > absDx;
    }

    /**
     * Check a fling velocity magnitude.
     *
     * @param velocity signed velocity on one axis
     * @return true when the magnitude exceeds the minimum fling velocity
     */
    public boolean meetsFlingVelocity(float velocity) {
        return Math.abs(velocity) > FLING_MIN_VELOCITY;
    }

    /**
     * Check the horizontal fling that opens a drawer.
     *
     * @param dx        horizontal displacement from the anchor point
     * @param velocityX horizontal fling velocity
     * @param threshold fling distance threshold in pixels
     * @return true when distance and velocity both pass
     */
    public boolean isHorizontalFling(float dx, float velocityX, float threshold) {
        return Math.abs(dx) >= threshold && meetsFlingVelocity(velocityX);
    }

    /**
     * Check the upward vertical fling that opens the bookmarks drawer.
     *
     * @param dy        upward vertical displacement from the touch-down point
     * @param velocityY vertical fling velocity, negative when upward
     * @param threshold vertical threshold in pixels
     * @return true when the fling is fast enough and upward
     */
    public boolean isVerticalFling(float dy, float velocityY, float threshold) {
        return dy >= threshold && velocityY < -FLING_MIN_VELOCITY;
    }

    /**
     * Check whether movement exceeds the touch slop.
     *
     * @param dx        horizontal displacement from the touch-down point
     * @param dy        vertical displacement from the touch-down point
     * @param touchSlop touch slop in pixels
     * @return true when the squared distance exceeds the squared slop
     */
    public boolean exceedsTouchSlop(float dx, float dy, float touchSlop) {
        return dx * dx + dy * dy > touchSlop * touchSlop;
    }
}
