package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewpager2.widget.ViewPager2;

/**
 * Locks the touch direction for a horizontal ViewPager2 inside vertical lists.
 * A vertical drag stays with the child list.
 * A horizontal drag cancels the child and moves the pager with fake drags.
 * This prevents vertical jitter while the user switches pages.
 */
public class DirectionLockSwipeLayout extends FrameLayout {

    /**
     * Vertical scrolling wins once it passes touch slop and stays dominant.
     * Horizontal pager swipes require a deliberate horizontal drag.
     */
    private static final float HORIZONTAL_LOCK_RATIO = 1.5f;
    static final int MODE_UNDECIDED = 0;
    static final int MODE_HORIZONTAL = 1;
    static final int MODE_VERTICAL = 2;

    private final int touchSlop;
    private ViewPager2 pager;
    private int mode = MODE_UNDECIDED;
    private float downX;
    private float downY;
    private float lastX;
    private boolean fakeDragging;

    public DirectionLockSwipeLayout(@NonNull Context context) {
        this(context, null);
    }

    public DirectionLockSwipeLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public DirectionLockSwipeLayout(@NonNull Context context, @Nullable AttributeSet attrs,
                                    int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    public void bindPager(@NonNull ViewPager2 pager) {
        this.pager = pager;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE
                && resolveAxis(event.getX() - downX, event.getY() - downY, touchSlop)
                == MODE_HORIZONTAL) {
            android.view.View child = this;
            while (child.getParent() instanceof android.view.View parent) {
                if (child.getLayoutParams() instanceof androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams params
                        && params.getBehavior() instanceof DampedBottomSheetBehavior behavior) {
                    behavior.lockHorizontalGesture(child);
                    break;
                }
                child = parent;
            }
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        // A scrolling child asks to keep the gesture. Keep the horizontal lock
        // possible until the drag is clearly vertical.
        if (mode == MODE_VERTICAL || !disallowIntercept) {
            super.requestDisallowInterceptTouchEvent(disallowIntercept);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        ViewPager2 target = pager;
        if (target == null || !target.isUserInputEnabled() || !hasMultiplePages(target)) {
            resetGesture();
            return false;
        }
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            resetGesture();
            downX = lastX = ev.getX();
            downY = ev.getY();
            return false;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            resetGesture();
            return false;
        }
        if (action != MotionEvent.ACTION_MOVE) return false;
        if (mode == MODE_HORIZONTAL) return true;
        if (mode == MODE_VERTICAL) return false;
        int axis = resolveAxis(ev.getX() - downX, ev.getY() - downY, touchSlop);
        if (axis == MODE_VERTICAL) {
            mode = MODE_VERTICAL;
            return false;
        }
        if (axis == MODE_HORIZONTAL && target.beginFakeDrag()) {
            mode = MODE_HORIZONTAL;
            fakeDragging = true;
            lastX = downX;
            return true;
        }
        return false;
    }

    /**
     * Resolves the axis of a drag from its offset.
     * Vertical wins once it passes touch slop and is at least as large as horizontal.
     * Horizontal requires deliberate travel past 1.5x touch slop and 1.5x vertical.
     */
    static int resolveAxis(float dx, float dy, int touchSlop) {
        float adx = Math.abs(dx);
        float ady = Math.abs(dy);
        if (ady >= touchSlop && ady >= adx) return MODE_VERTICAL;
        if (adx >= touchSlop * HORIZONTAL_LOCK_RATIO && adx > ady * HORIZONTAL_LOCK_RATIO) {
            return MODE_HORIZONTAL;
        }
        return MODE_UNDECIDED;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!fakeDragging || pager == null) {
            return super.onTouchEvent(ev);
        }
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE) {
            dragPagerTo(ev.getX());
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            fakeDragging = false;
            pager.endFakeDrag();
            resetGesture();
            return true;
        }
        return true;
    }

    private void dragPagerTo(float x) {
        float delta = x - lastX;
        lastX = x;
        if (delta != 0f) pager.fakeDragBy(delta);
    }

    private boolean hasMultiplePages(ViewPager2 target) {
        return target.getAdapter() != null && target.getAdapter().getItemCount() > 1;
    }

    private void resetGesture() {
        if (fakeDragging && pager != null) {
            fakeDragging = false;
            pager.endFakeDrag();
        }
        fakeDragging = false;
        mode = MODE_UNDECIDED;
        downX = 0f;
        downY = 0f;
        lastX = 0f;
    }
}
