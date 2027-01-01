package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.view.ViewCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;

/**
 * Bottom sheet behavior with resistance before a downward drag hides the sheet.
 * A downward nested scroll at the end of a list first consumes a start distance.
 * The sheet then moves at a reduced ratio.
 * The sheet hides only after the moved distance passes the hide fraction.
 */
public class DampedBottomSheetBehavior<V extends View> extends BottomSheetBehavior<V> {

    private static final float DRAG_START_DP = 12f;
    private static final float DAMPING_RATIO = 0.75f;
    private static final float HIDE_FRACTION = 0.22f;

    private final float dragStartPx;
    private final float damping;
    private final float hideFraction;
    private float accumulatedDownPx;
    private boolean downDragActive;
    private float downX;
    private float downY;
    /** True from the first horizontal move until the finger lifts. */
    private boolean horizontalGesture;

    public DampedBottomSheetBehavior() {
        this(android.content.res.Resources.getSystem().getDisplayMetrics().density);
    }

    public DampedBottomSheetBehavior(@NonNull Context context, AttributeSet attrs) {
        super(context, attrs);
        this.dragStartPx = DRAG_START_DP * context.getResources().getDisplayMetrics().density;
        this.damping = DAMPING_RATIO;
        this.hideFraction = HIDE_FRACTION;
    }

    private DampedBottomSheetBehavior(float density) {
        this.dragStartPx = DRAG_START_DP * density;
        this.damping = DAMPING_RATIO;
        this.hideFraction = HIDE_FRACTION;
    }

    /** Returns the sheet offset for a downward drag distance after the start distance. */
    public static int dampedOffset(float accumulatedDownPx, float dragStartPx, float damping) {
        if (accumulatedDownPx <= dragStartPx) return 0;
        return Math.round((accumulatedDownPx - dragStartPx) * damping);
    }

    /** Returns true when a released drag must hide the sheet. */
    public static boolean shouldHideAfterDrag(int movedDownPx, int sheetHeightPx, float hideFraction) {
        if (movedDownPx <= 0 || sheetHeightPx <= 0) return false;
        return movedDownPx >= sheetHeightPx * hideFraction;
    }

    /**
     * Stops the sheet from following a gesture that is already horizontal.
     * A horizontal swipe must not close the sheet or move it down.
     */
    @Override
    public boolean onInterceptTouchEvent(@NonNull CoordinatorLayout parent, @NonNull V child,
                                         @NonNull MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                horizontalGesture = false;
                break;
            case MotionEvent.ACTION_MOVE: {
                if (!horizontalGesture) {
                    int slop = ViewConfiguration.get(parent.getContext()).getScaledTouchSlop();
                    int axis = DirectionLockSwipeLayout.resolveAxis(
                            event.getX() - downX, event.getY() - downY, slop);
                    if (axis == DirectionLockSwipeLayout.MODE_HORIZONTAL) {
                        horizontalGesture = true;
                    } else if (axis != DirectionLockSwipeLayout.MODE_VERTICAL) {
                        // Wait for a clear vertical drag. A diagonal start must
                        // not let the sheet follow the finger before the axis
                        // is known.
                        return false;
                    }
                }
                if (horizontalGesture) return false;
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                horizontalGesture = false;
                break;
            default:
                break;
        }
        return super.onInterceptTouchEvent(parent, child, event);
    }

    void lockHorizontalGesture(V child) {
        horizontalGesture = true;
        downDragActive = false;
        accumulatedDownPx = 0f;
        ViewCompat.offsetTopAndBottom(child, getExpandedOffset() - child.getTop());
        setState(STATE_EXPANDED);
    }

    @Override
    public boolean onStartNestedScroll(@NonNull CoordinatorLayout parent, @NonNull V child,
                                       @NonNull View directTargetChild, @NonNull View target,
                                       int axes, int type) {
        boolean result = super.onStartNestedScroll(parent, child, directTargetChild, target, axes, type);
        if ((axes & ViewCompat.SCROLL_AXIS_VERTICAL) != 0) {
            downDragActive = false;
            accumulatedDownPx = 0f;
        }
        return result;
    }

    @Override
    public void onNestedPreScroll(@NonNull CoordinatorLayout coordinatorLayout, @NonNull V child,
                                  @NonNull View target, int dx, int dy,
                                  @NonNull int[] consumed, int type) {
        if (horizontalGesture) return;
        if (type == ViewCompat.TYPE_TOUCH) {
            int state = getState();
            if (dy < 0 && !target.canScrollVertically(-1)
                    && (state == STATE_EXPANDED
                    || (downDragActive && state == STATE_DRAGGING))) {
                if (!downDragActive) {
                    downDragActive = true;
                    accumulatedDownPx = 0f;
                }
                accumulatedDownPx += -dy;
                int desired = dampedOffset(accumulatedDownPx, dragStartPx, damping);
                int current = child.getTop() - getExpandedOffset();
                int delta = desired - current;
                if (delta > 0) {
                    int[] ignored = new int[2];
                    super.onNestedPreScroll(coordinatorLayout, child, target, 0, -delta, ignored, type);
                }
                consumed[1] = dy;
                return;
            }
            if (downDragActive) {
                if (dy > 0) {
                    accumulatedDownPx = Math.max(0f, accumulatedDownPx - dy);
                    int desired = dampedOffset(accumulatedDownPx, dragStartPx, damping);
                    int current = child.getTop() - getExpandedOffset();
                    int delta = desired - current;
                    if (delta != 0) {
                        int[] ignored = new int[2];
                        super.onNestedPreScroll(coordinatorLayout, child, target, 0, -delta, ignored, type);
                    }
                    if (accumulatedDownPx <= 0f && child.getTop() <= getExpandedOffset()) {
                        downDragActive = false;
                    }
                    if (child.getTop() > getExpandedOffset() || delta != 0) {
                        consumed[1] = dy;
                        return;
                    }
                } else {
                    downDragActive = false;
                    accumulatedDownPx = 0f;
                }
            }
        }
        super.onNestedPreScroll(coordinatorLayout, child, target, dx, dy, consumed, type);
    }

    @Override
    public void onStopNestedScroll(@NonNull CoordinatorLayout coordinatorLayout, @NonNull V child,
                                   @NonNull View target, int type) {
        if (horizontalGesture) {
            lockHorizontalGesture(child);
            return;
        }
        if (type == ViewCompat.TYPE_TOUCH && downDragActive) {
            int moved = child.getTop() - getExpandedOffset();
            boolean hide = shouldHideAfterDrag(moved, child.getHeight(), hideFraction);
            downDragActive = false;
            accumulatedDownPx = 0f;
            setState(hide ? STATE_HIDDEN : STATE_EXPANDED);
            return;
        }
        super.onStopNestedScroll(coordinatorLayout, child, target, type);
    }
}
