package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure dispatch rules for pane touch gestures.
 *
 * <p>Mirror the decision logic of the touch dispatcher without any view
 * dependency. Callers pass action codes as plain ints. Action values match
 * the framework touch stream: 0 = down, 1 = up, 2 = move, 3 = cancel,
 * 5 = pointer down.</p>
 */
public final class TouchDispatchRules {

    public static final TouchDispatchRules defaultInstance = new TouchDispatchRules();

    /** Action code for a new press. */
    public static final int ACTION_DOWN = 0;
    /** Action code for a release. */
    public static final int ACTION_UP = 1;
    /** Action code for a drag step. */
    public static final int ACTION_MOVE = 2;
    /** Action code for a cancelled stream. */
    public static final int ACTION_CANCEL = 3;
    /** Action code for an extra finger press. */
    public static final int ACTION_POINTER_DOWN = 5;

    /** Interior guard band, in dp, kept free of pane switching. */
    public static final int EDGE_GUARD_DP = 32;

    private TouchDispatchRules() {
    }

    /** Convert the edge guard band from dp to pixels. */
    public int edgeGuardPx(float density) {
        return Math.round(EDGE_GUARD_DP * density);
    }

    /**
     * Report whether an X coordinate falls inside the interior band
     * {@code [edgeGuardPx, screenWidth - edgeGuardPx]}. Touches inside the
     * band may switch the pane. Touches in the bezel stay for back and
     * drawer swipes.
     */
    public boolean isInteriorX(float x, int edgeGuardPx, int screenWidth) {
        return x >= edgeGuardPx && x <= screenWidth - edgeGuardPx;
    }

    /**
     * Report whether a point falls inside a pane rectangle.
     * The left and top edges belong to the pane. The right and bottom edges
     * do not.
     */
    public boolean isInsidePane(float x, float y, float left, float top, float right, float bottom) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    /**
     * Report whether a move gesture is a vertical swipe long enough to
     * commit the pane. Both deltas are absolute values.
     */
    public boolean isVerticalSwipe(float dx, float dy, float touchSlop) {
        return dy > touchSlop && dy > dx;
    }

    /**
     * Report whether the move branch may commit a pane.
     * The pane must be touched, the gesture must not have selected it yet,
     * and all drawers must be closed.
     */
    public boolean canCommitOnMove(int touchedPane, boolean paneSelectedOnGesture, boolean drawersClosed) {
        return touchedPane != 0 && !paneSelectedOnGesture && drawersClosed;
    }

    /** Report whether the touched pane differs from the selected pane. */
    public boolean shouldSwitchPane(int lastPaneSelected, int pane) {
        return lastPaneSelected != pane;
    }

    /** Report whether an action resets the pane gesture state. */
    public boolean isResetAction(int action) {
        return action == ACTION_CANCEL || action == ACTION_POINTER_DOWN;
    }

    /**
     * Report whether a press outside the open bookmarks drawer closes it.
     * The point coordinates are raw screen coordinates.
     */
    public boolean closesBookmarksDrawer(boolean drawerOpen, int action, float rawX, float rawY,
                                         float left, float top, float right, float bottom) {
        return drawerOpen
                && action == ACTION_DOWN
                && !isInsidePane(rawX, rawY, left, top, right, bottom);
    }

    /**
     * Report whether a release commits the pane.
     * The pane must be touched and the gesture must not have selected it.
     */
    public boolean commitsPaneOnUp(int touchedPane, boolean paneSelectedOnGesture) {
        return touchedPane != 0 && !paneSelectedOnGesture;
    }

    /**
     * Report whether a press inside a pane selects it immediately.
     * The point must be inside the pane and inside the interior band.
     */
    public boolean selectsPaneOnDown(boolean drawersClosed, boolean insidePane, float x, int edgeGuardPx, int screenWidth) {
        return drawersClosed && insidePane && isInteriorX(x, edgeGuardPx, screenWidth);
    }
}