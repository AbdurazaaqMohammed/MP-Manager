package io.github.abdurazaaqmohammed.ui.main;

import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.view.GestureDetectorCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.main.BottomBarGestureRules;
import io.github.abdurazaaqmohammed.ui.system.BatteryMonitorHelper;

/** Bottom-bar gesture + right-drawer toggle cluster moved byte-identical from MainActivity. */
final class BottomBarGestureOps {

    private BottomBarGestureOps() {
    }


    static void openRightMenuDrawer(MainActivity main) {
    if (main.drawerLayout == null) return;
    main.pendingBackgroundDrawerClose &= ~GravityCompat.END;
    // Open first, build after: drawer animation must not wait on view building.
    main.drawerLayout.openDrawer(GravityCompat.END);
    main.isRightDrawerOpen = true;
    BatteryMonitorHelper.startBatteryMonitor(main.handler, main.batteryTicker, main, main.batteryMonitorText);
    main.refreshRightMenuDrawer();
    }

    static boolean isDescendantOf(View view, View ancestor) {
    if (view == null || ancestor == null) return false;
    if (view == ancestor) return true;
    android.view.ViewParent parent = view.getParent();
    while (parent instanceof View p) {
        if (p == ancestor) return true;
        parent = p.getParent();
    }
    return false;
    }

    /**
     * Installs responsive horizontal (drawers) and vertical (bookmarks) swipe detection across the
     * bottom bar, its scroll wrapper (via {@link BottomBarGestureScrollView}), and the optional
     * second overflow row without blocking scrolling when extra buttons overflow the viewport.
     */
    static void setupBottomBarGestures(MainActivity main) {
    final int touchSlop = ViewConfiguration.get(main).getScaledTouchSlop();
    final float density = main.getResources().getDisplayMetrics().density;
    final float horizontalThreshold = 22f * density;
    final float flingThreshold = 14f * density;
    final float verticalThreshold = 40f * density;
    final float[] downRaw = new float[2];
    final float[] scrollOriginRaw = new float[2];
    final boolean[] swipeTriggered = new boolean[1];
    final java.util.function.Consumer<Boolean> triggerDrawerSwipe = openRight -> {
        swipeTriggered[0] = true;
        if (openRight) {
            openRightMenuDrawer(main);
        } else {
            main.openSidebarDrawer();
        }
    };

    final java.util.function.Predicate<MotionEvent> tryTriggerSwipe = event -> {
        if (swipeTriggered[0]) return true;
        float rawDxFromOrigin = event.getRawX() - scrollOriginRaw[0];
        float rawDyFromDown = downRaw[1] - event.getRawY();
        if (BottomBarGestureRules.defaultInstance.isHorizontalDominant(rawDxFromOrigin, rawDyFromDown)) {
            int scrollDir = BottomBarGestureRules.defaultInstance.horizontalScrollDirection(rawDxFromOrigin);
            if (main.bottomBarCanScrollHorizontally(scrollDir)) {
                // Anchor edge-swipe measurement at the moment scrolling hits its bound.
                scrollOriginRaw[0] = event.getRawX();
                return false;
            }
            if (BottomBarGestureRules.defaultInstance.meetsHorizontalThreshold(rawDxFromOrigin, horizontalThreshold)) {
                boolean isRtl = main.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                triggerDrawerSwipe.accept(isRtl ? (rawDxFromOrigin > 0) : (rawDxFromOrigin < 0));
                return true;
            }
        } else if (rawDyFromDown >= verticalThreshold
                && rawDyFromDown > Math.abs(event.getRawX() - downRaw[0])) {
            swipeTriggered[0] = true;
            BookmarksLazyInitOps.openBookmarksDrawer(main);
            return true;
        }
        return false;
    };

    main.bottomBarGestureDetector = new GestureDetectorCompat(main,
            new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(@NonNull MotionEvent e) {
                    return true;
                }

                @Override
                public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2,
                                       float velocityX, float velocityY) {
                    if (swipeTriggered[0] || e1 == null) return false;
                    float dx = e2.getRawX() - scrollOriginRaw[0];
                    float dy = downRaw[1] - e2.getRawY();
                    if (Math.abs(dx) > Math.abs(dy)) {
                        int scrollDir = dx < 0 ? 1 : -1;
                        if (main.bottomBarCanScrollHorizontally(scrollDir)) return false;
                        if (Math.abs(dx) >= flingThreshold && Math.abs(velocityX) > 150) {
                            boolean isRtl = main.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                            triggerDrawerSwipe.accept(isRtl ? (dx > 0) : (dx < 0));
                            return true;
                        }
                    } else if (dy >= verticalThreshold && velocityY < -150) {
                        swipeTriggered[0] = true;
                        BookmarksLazyInitOps.openBookmarksDrawer(main);
                        return true;
                    }
                    return false;
                }
            });
    final java.util.function.Predicate<MotionEvent> observeSwipeEvent = event -> {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downRaw[0] = event.getRawX();
            downRaw[1] = event.getRawY();
            scrollOriginRaw[0] = downRaw[0];
            scrollOriginRaw[1] = downRaw[1];
            swipeTriggered[0] = false;
        } else if (action == MotionEvent.ACTION_MOVE) {
            tryTriggerSwipe.test(event);
        }
        main.bottomBarGestureDetector.onTouchEvent(event);
        return swipeTriggered[0];
    };

    BottomBarGestureScrollView bottomBarScroll = main.findViewById(R.id.bottomBarScroll);
    if (bottomBarScroll != null) {
        bottomBarScroll.setGestureObserver(observeSwipeEvent::test);
    }

    main.bottomBarTouchListener = (v, event) -> {
        int action = event.getActionMasked();
        int vid = v.getId();
        boolean isButton = vid != R.id.bottomBar
                && vid != R.id.bottomBarScroll
                && vid != R.id.bottomBarExtraRow
                && vid != R.id.bottomBarContainer;
        boolean insideScroll = isDescendantOf(v, bottomBarScroll);
        if (!insideScroll) {
            observeSwipeEvent.test(event);
        }
        if (action == MotionEvent.ACTION_MOVE) {
            float dx = event.getRawX() - downRaw[0];
            float dy = downRaw[1] - event.getRawY();
            if (isButton && dx * dx + dy * dy > touchSlop * touchSlop) {
                v.cancelLongPress();
                v.setPressed(false);
            }
            if (swipeTriggered[0] && isButton) {
                v.cancelLongPress();
                v.setPressed(false);
                return true;
            }
        }
        if (swipeTriggered[0]
                && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
                && isButton) {
            v.cancelLongPress();
            v.setPressed(false);
            return action == MotionEvent.ACTION_UP;
        }
        return vid == R.id.bottomBar || vid == R.id.bottomBarExtraRow || vid == R.id.bottomBarContainer;
    };
    }

    static void toggleRightMenuDrawer(MainActivity main) {
    if (main.drawerLayout == null) return;
    if (main.drawerLayout.isDrawerOpen(GravityCompat.END)) {
        main.drawerLayout.closeDrawer(GravityCompat.END);
        main.isRightDrawerOpen = false;
        BatteryMonitorHelper.stopBatteryMonitor(main.handler, main.batteryTicker);
    } else {
        openRightMenuDrawer(main);
    }
    }
}
