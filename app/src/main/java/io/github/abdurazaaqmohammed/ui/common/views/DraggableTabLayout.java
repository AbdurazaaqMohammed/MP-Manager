package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.color.MaterialColors;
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

    private static final long DRAG_HOLD_MS = 260L;
    private static final long ANIM_DURATION_MS = 150L;

    private int minDragIndex;
    private OnTabMoveListener onTabMoveListener;
    private int touchSlop;
    private int edgeSize;

    private int downTab = -1;
    private int draggingTab = -1;
    private int currentTargetTab = -1;
    private float downRawX;
    private float downRawY;
    private float lastRawX;
    private int dragStartScrollX;
    private boolean edgeScrollPosted;
    private boolean horizontalLock;
    private Drawable savedTabBackground;
    private boolean savedClipChildren = true;
    private boolean savedClipToPadding = true;
    private boolean savedStripClipChildren = true;
    private boolean savedStripClipToPadding = true;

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
            horizontalLock = false;
            downRawX = lastRawX = event.getRawX();
            downRawY = event.getRawY();
            downTab = findTabIndexAt(event.getRawX(), event.getRawY());
            if (canDragTab(downTab)) {
                postDelayed(longPressRunnable, DRAG_HOLD_MS);
            } else {
                downTab = -1;
            }
            return super.dispatchTouchEvent(event);
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (draggingTab >= 0) {
                requestDisallowInterceptTouchEvent(true);
                lastRawX = event.getRawX();
                updateDraggedTranslation();
                startEdgeScrollIfNeeded();
                return true;
            }
            float dx = event.getRawX() - downRawX;
            float dy = event.getRawY() - downRawY;
            if (!horizontalLock && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                horizontalLock = true;
                requestDisallowInterceptTouchEvent(true);
            }
            if (downTab >= 0) {
                if (dx * dx + dy * dy > (float) touchSlop * touchSlop) {
                    cancelPendingLongPress();
                    downTab = -1;
                }
            }
            return super.dispatchTouchEvent(event);
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            cancelPendingLongPress();
            horizontalLock = false;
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
            resetAllViews();
            draggingTab = -1;
            currentTargetTab = -1;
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
        currentTargetTab = downTab;
        dragStartScrollX = getScrollX();
        lastRawX = downRawX;
        // Clear the pressed state of the tab view without a click.
        MotionEvent cancel = MotionEvent.obtain(SystemClock.uptimeMillis(),
                SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();

        savedClipChildren = getClipChildren();
        savedClipToPadding = getClipToPadding();
        setClipChildren(false);
        setClipToPadding(false);
        if (getChildAt(0) instanceof ViewGroup strip) {
            savedStripClipChildren = strip.getClipChildren();
            savedStripClipToPadding = strip.getClipToPadding();
            strip.setClipChildren(false);
            strip.setClipToPadding(false);
        }

        savedTabBackground = tab.view.getBackground();
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(dp(10f));
        // Intentional literal: fallback only if the theme lacks the token.
        pill.setColor(MaterialColors.getColor(tab.view,
                com.google.android.material.R.attr.colorSecondaryContainer,
                Color.argb(48, 128, 128, 128)));
        pill.setStroke(Math.max(1, dp(1.5f)), MaterialColors.getColor(tab.view,
                com.google.android.material.R.attr.colorPrimary, Color.GRAY));
        tab.view.setBackground(pill);

        tab.view.animate().cancel();
        tab.view.animate()
                .scaleX(1.07f)
                .scaleY(1.07f)
                .translationZ(dp(8f))
                .alpha(0.96f)
                .setDuration(120L)
                .start();

        for (int i = 0; i < getTabCount(); i++) {
            if (i == draggingTab) continue;
            Tab otherTab = getTabAt(i);
            View other = otherTab != null ? otherTab.view : null;
            if (other != null) {
                other.animate().cancel();
                other.animate().alpha(0.6f).setDuration(120L).start();
            }
        }
        Haptics.perform(this, Haptics.Event.LONG_PRESS);
    }

    private void updateDraggedTranslation() {
        View view = draggedView();
        if (view == null) return;
        float dx = (lastRawX - downRawX) + (getScrollX() - dragStartScrollX);
        int minLeft = Integer.MAX_VALUE;
        int maxRight = Integer.MIN_VALUE;
        for (int i = minDragIndex; i < getTabCount(); i++) {
            Tab tab = getTabAt(i);
            View v = tab != null ? tab.view : null;
            if (v == null) continue;
            minLeft = Math.min(minLeft, v.getLeft());
            maxRight = Math.max(maxRight, v.getRight());
        }
        if (minLeft <= maxRight) {
            float minDx = minLeft - view.getLeft();
            float maxDx = maxRight - view.getRight();
            dx = Math.max(minDx, Math.min(maxDx, dx));
        }
        view.setTranslationX(dx);

        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        float draggedCenterX = loc[0] + view.getWidth() / 2f;
        int target = findTargetIndex(draggedCenterX, currentTargetTab);
        if (target >= minDragIndex && target != currentTargetTab) {
            currentTargetTab = target;
            Haptics.perform(this, Haptics.Event.SELECTION);
            animateSiblingsForTarget(target);
        }
    }

    private void animateSiblingsForTarget(int target) {
        View dragged = draggedView();
        if (dragged == null) return;
        float draggedWidth = dragged.getWidth();
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < getTabCount(); i++) {
            if (i == draggingTab) continue;
            Tab tab = getTabAt(i);
            View v = tab != null ? tab.view : null;
            if (v == null) continue;
            float shift = 0f;
            if (target > draggingTab && i > draggingTab && i <= target) {
                shift = rtl ? draggedWidth : -draggedWidth;
            } else if (target < draggingTab && i >= target && i < draggingTab) {
                shift = rtl ? -draggedWidth : draggedWidth;
            }
            v.animate().translationX(shift).setDuration(ANIM_DURATION_MS).start();
        }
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
        int to = currentTargetTab;
        if (commit && to == from) {
            View dragged = draggedView();
            if (dragged != null) {
                int[] loc = new int[2];
                dragged.getLocationOnScreen(loc);
                to = findTargetIndex(loc[0] + dragged.getWidth() / 2f, from);
            } else {
                to = findTargetIndex(rawX, from);
            }
        }
        removeCallbacks(edgeScrollRunnable);
        edgeScrollPosted = false;
        resetAllViews();
        draggingTab = -1;
        currentTargetTab = -1;
        downTab = -1;
        if (!commit || onTabMoveListener == null) return;
        if (to < minDragIndex || to == from) return;
        final int fromIndex = from;
        final int toIndex = to;
        post(() -> onTabMoveListener.onTabMoved(fromIndex, toIndex));
    }

    private void resetAllViews() {
        View dragged = draggedView();
        for (int i = 0; i < getTabCount(); i++) {
            Tab tab = getTabAt(i);
            View v = tab != null ? tab.view : null;
            if (v == null) continue;
            v.animate().cancel();
            v.setTranslationX(0f);
            v.setTranslationZ(0f);
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setAlpha(1f);
        }
        if (dragged != null) {
            dragged.setBackground(savedTabBackground);
        }
        savedTabBackground = null;
        setClipChildren(savedClipChildren);
        setClipToPadding(savedClipToPadding);
        if (getChildAt(0) instanceof ViewGroup strip) {
            strip.setClipChildren(savedStripClipChildren);
            strip.setClipToPadding(savedStripClipToPadding);
        }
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
            float center = (location[0] - view.getTranslationX()) + view.getWidth() / 2f;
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
