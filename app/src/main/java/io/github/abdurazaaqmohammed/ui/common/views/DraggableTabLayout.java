package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.tabs.TabLayout;

import io.github.abdurazaaqmohammed.ui.common.util.Haptics;

/**
 * TabLayout that reorders tabs with a long press and a horizontal drag.
 * Tabs below the minimum drag index stay fixed.
 */
public class DraggableTabLayout extends TabLayout {

    public interface OnTabMoveListener {
        void onTabMoved(int fromIndex, int toIndex);
    }

    private int minDragIndex;
    private OnTabMoveListener onTabMoveListener;
    private int touchSlop;
    private int edgeSize;

    private int downTab = -1;
    private int draggingTab = -1;
    private float downRawX;
    private float downRawY;
    private float lastRawX;
    private int dragStartScrollX;
    private boolean edgeScrollPosted;

    private final Runnable longPressRunnable = this::startDrag;

    private final Runnable edgeScrollRunnable = new Runnable() {
        @Override
        public void run() {
            edgeScrollPosted = false;
            if (draggingTab < 0) return;
            int[] location = new int[2];
            getLocationOnScreen(location);
            float localX = lastRawX - location[0];
            int delta = 0;
            if (localX < edgeSize) delta = -edgeStep();
            else if (localX > getWidth() - edgeSize) delta = edgeStep();
            if (delta == 0) return;
            int before = getScrollX();
            scrollBy(delta, 0);
            if (getScrollX() != before) {
                updateDraggedTranslation();
                edgeScrollPosted = true;
                postDelayed(this, 16);
            }
        }
    };

    public DraggableTabLayout(@NonNull Context context) {
        this(context, null);
    }

    public DraggableTabLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, com.google.android.material.R.attr.tabStyle);
    }

    public DraggableTabLayout(@NonNull Context context, @Nullable AttributeSet attrs,
                              int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        edgeSize = Math.round(48f * context.getResources().getDisplayMetrics().density);
    }

    public void setMinDragIndex(int minDragIndex) {
        this.minDragIndex = Math.max(0, minDragIndex);
    }

    public void setOnTabMoveListener(@Nullable OnTabMoveListener listener) {
        this.onTabMoveListener = listener;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            cancelPendingLongPress();
            downRawX = lastRawX = event.getRawX();
            downRawY = event.getRawY();
            downTab = findTabIndexAt(event.getRawX(), event.getRawY());
            // Keep a vertical parent drag, such as a bottom sheet, from
            // stealing a horizontal tab swipe with small vertical drift.
            requestDisallowInterceptTouchEvent(true);
            if (canDragTab(downTab)) {
                postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout());
            } else {
                downTab = -1;
            }
            return super.dispatchTouchEvent(event);
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (draggingTab >= 0) {
                lastRawX = event.getRawX();
                updateDraggedTranslation();
                startEdgeScrollIfNeeded();
                return true;
            }
            if (downTab >= 0) {
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (dx * dx + dy * dy > (float) touchSlop * touchSlop) {
                    cancelPendingLongPress();
                    downTab = -1;
                }
            }
            return super.dispatchTouchEvent(event);
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            cancelPendingLongPress();
            requestDisallowInterceptTouchEvent(false);
            if (draggingTab >= 0) {
                finishDrag(action == MotionEvent.ACTION_UP, event.getRawX());
                return true;
            }
            downTab = -1;
            return super.dispatchTouchEvent(event);
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelPendingLongPress();
        removeCallbacks(edgeScrollRunnable);
        edgeScrollPosted = false;
        if (draggingTab >= 0) {
            resetDraggedView();
            draggingTab = -1;
        }
        downTab = -1;
        super.onDetachedFromWindow();
    }

    private boolean canDragTab(int index) {
        if (onTabMoveListener == null) return false;
        if (index < minDragIndex || index >= getTabCount()) return false;
        return getTabCount() > minDragIndex + 1;
    }

    private void cancelPendingLongPress() {
        removeCallbacks(longPressRunnable);
    }

    private void startDrag() {
        if (!canDragTab(downTab)) return;
        Tab tab = getTabAt(downTab);
        if (tab == null || tab.view == null) return;
        draggingTab = downTab;
        dragStartScrollX = getScrollX();
        lastRawX = downRawX;
        // Clear the pressed state of the tab view without a click.
        MotionEvent cancel = MotionEvent.obtain(SystemClock.uptimeMillis(),
                SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
        tab.view.setTranslationZ(dp(6f));
        tab.view.setAlpha(0.9f);
        Haptics.perform(this, Haptics.Event.LONG_PRESS);
    }

    private void updateDraggedTranslation() {
        View view = draggedView();
        if (view == null) return;
        float dx = (lastRawX - downRawX) + (getScrollX() - dragStartScrollX);
        view.setTranslationX(dx);
    }

    private void startEdgeScrollIfNeeded() {
        if (edgeScrollPosted) return;
        int[] location = new int[2];
        getLocationOnScreen(location);
        float localX = lastRawX - location[0];
        if (localX < edgeSize || localX > getWidth() - edgeSize) {
            edgeScrollPosted = true;
            postDelayed(edgeScrollRunnable, 16);
        }
    }

    private void finishDrag(boolean commit, float rawX) {
        int from = draggingTab;
        removeCallbacks(edgeScrollRunnable);
        edgeScrollPosted = false;
        resetDraggedView();
        draggingTab = -1;
        downTab = -1;
        if (!commit || onTabMoveListener == null) return;
        int to = findTargetIndex(rawX, from);
        if (to == from) return;
        final int fromIndex = from;
        final int toIndex = to;
        post(() -> onTabMoveListener.onTabMoved(fromIndex, toIndex));
    }

    private void resetDraggedView() {
        View view = draggedView();
        if (view == null) return;
        view.setTranslationX(0f);
        view.setTranslationZ(0f);
        view.setAlpha(1f);
    }

    private View draggedView() {
        Tab tab = draggingTab >= 0 ? getTabAt(draggingTab) : null;
        return tab != null ? tab.view : null;
    }

    private int findTabIndexAt(float rawX, float rawY) {
        int[] location = new int[2];
        for (int i = 0; i < getTabCount(); i++) {
            Tab tab = getTabAt(i);
            View view = tab != null ? tab.view : null;
            if (view == null) continue;
            view.getLocationOnScreen(location);
            if (rawX >= location[0] && rawX <= location[0] + view.getWidth()
                    && rawY >= location[1] && rawY <= location[1] + view.getHeight()) {
                return i;
            }
        }
        return -1;
    }

    private int findTargetIndex(float rawX, int fallback) {
        int best = fallback;
        float bestDistance = Float.MAX_VALUE;
        int[] location = new int[2];
        for (int i = minDragIndex; i < getTabCount(); i++) {
            Tab tab = getTabAt(i);
            View view = tab != null ? tab.view : null;
            if (view == null) continue;
            view.getLocationOnScreen(location);
            float center = location[0] + view.getWidth() / 2f;
            float distance = Math.abs(rawX - center);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    private int edgeStep() {
        return Math.max(4, Math.round(6f * getResources().getDisplayMetrics().density));
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
