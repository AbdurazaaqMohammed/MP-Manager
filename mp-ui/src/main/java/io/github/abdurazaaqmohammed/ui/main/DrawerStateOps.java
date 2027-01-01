package io.github.abdurazaaqmohammed.ui.main;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.bottomsheet.BottomSheetBehavior;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.system.BatteryMonitorHelper;

/**
 * W-13 pass 2 (R15): bookmarks sheet and drawer listener blocks extracted
 * from MainActivity onCreate. Bodies byte-identical; instance access via
 * {@code main}.
 */
final class DrawerStateOps {
    private DrawerStateOps() {
    }

    static void bindBookmarksSheet(MainActivity main) {
        main.bottomSheetBehavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull View bottomSheet, int newState) {
                if (newState == BottomSheetBehavior.STATE_COLLAPSED) {
                    main.bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
                    return;
                }
                main.isBookmarksDrawerOpen = (newState != BottomSheetBehavior.STATE_HIDDEN);
                boolean settledOpen = (newState == BottomSheetBehavior.STATE_EXPANDED
                        || newState == BottomSheetBehavior.STATE_HALF_EXPANDED);
                // Direct-drag open path: build content if it was never set up.
                if (settledOpen && !main.bookmarksReady) {
                    try {
                        BookmarksLazyInitOps.ensureBookmarksReady(main);
                        main.showHistory(main.navigation.historyFor(main.lastPaneSelected == 1));
                    } catch (Exception ignored) {
                    }
                }
                if (main.bookmarksUI != null) {
                    main.bookmarksUI.setDrawerVisible(settledOpen);
                    if (newState == BottomSheetBehavior.STATE_HIDDEN) {
                        main.bookmarksUI.exitOrganizeModeIfActive();
                        main.bookmarksUI.exitHistoryBatchModeIfActive();
                    }
                }
            }

            @Override
            public void onSlide(@NonNull View bottomSheet, float slideOffset) {
            }
        });
    }

    static void bindDrawerListener(MainActivity main) {
        main.drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            @Override
            public void onDrawerStateChanged(int newState) {
                // A drawer can consume the stream without cancelling the Activity's copy.
                if (newState != DrawerLayout.STATE_IDLE) {
                    main.touchedPane = 0;
                    main.paneSelectedOnGesture = false;
                }
            }

            @Override
            public void onDrawerOpened(View drawerView) {
                main.touchedPane = 0;
                main.paneSelectedOnGesture = false;
                if (drawerView.getId() == R.id.right_menu_drawer) {
                    main.isRightDrawerOpen = true;
                    BatteryMonitorHelper.startBatteryMonitor(main.handler, main.batteryTicker, main, main.batteryMonitorText);
                    main.refreshRightMenuDrawer();
                    if (main.rightMenu != null) main.rightMenu.setDrawerVisible(true);
                    return;
                }
                // Edge-swipe opens bypass openSidebarDrawer(): ensure data here too.
                try {
                    main.sidebar.updateMinimizedProcessesVisibility();
                    BookmarksLazyInitOps.ensureSidebarReady(main);
                } catch (Exception ignored) {
                }
                // Packs load on a background thread; rebind so groups that
                // finished after the first render appear without a restart.
                try {
                    main.refreshSidebarAsync(main.getSidebarSectionOrder());
                } catch (Exception ignored) {
                }
                main.isSidebarDrawerOpen = true;
                main.sidebar.setDrawerVisible(true);
            }
            @Override
            public void onDrawerClosed(View drawerView) {
                if (drawerView.getId() == R.id.right_menu_drawer) {
                    main.isRightDrawerOpen = false;
                    BatteryMonitorHelper.stopBatteryMonitor(main.handler, main.batteryTicker);
                    if (main.rightMenu != null) {
                        main.rightMenu.setDrawerVisible(false);
                        main.rightMenu.exitOrganizeModeIfActive();
                    }
                } else if (drawerView.getId() == R.id.sidebar_drawer) {
                    main.isSidebarDrawerOpen = false;
                    if (main.sidebar != null) {
                        main.sidebar.setDrawerVisible(false);
                        main.sidebar.exitOrganizeModeIfActive();
                    }
                }
            }
        });
    }
}
