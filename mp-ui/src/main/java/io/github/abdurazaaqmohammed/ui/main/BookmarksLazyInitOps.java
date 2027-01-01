package io.github.abdurazaaqmohammed.ui.main;

import android.view.ViewGroup;
import android.widget.ListView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.NavigationHistoryEntry;

/**
 * W-13 pass 2 (R09): bookmarks drawer lazy init and drawer state extracted
 * from MainActivity. Bodies byte-identical; instance access via {@code main}.
 */
public final class BookmarksLazyInitOps {
    private BookmarksLazyInitOps() {
    }

    public static void openBookmarksDrawer(MainActivity main) {
        try {
            ensureBookmarksReady(main);
        } catch (Exception ignored) {
        }
        try {
            main.findViewById(R.id.bookmarks_drawer).post(() -> {
                try {
                    main.showHistory(main.navigation.historyFor(main.lastPaneSelected == 1));
                    if (main.bookmarksUI != null) main.bookmarksUI.refreshActivePageNestedScrolling();
                    main.bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                    main.isBookmarksDrawerOpen = true;
                    if (main.bookmarksUI != null) main.bookmarksUI.setDrawerVisible(true);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }


    static void ensureSidebarReady(MainActivity main) {
        if (main.sidebarReady) return;
        main.sidebarReady = true;
        try {
            ensureBookmarksReady(main);
        } catch (Exception ignored) {
        }
        try {
            main.sidebar.ensureSidebarData();
        } catch (Exception ignored) {
        }
    }

    static void ensureBookmarksReady(MainActivity main) {
        if (main.bookmarksReady) return;
        main.bookmarksReady = true;
        try {
            ListView hl = new ListView(main);
            hl.setDivider(null);
            hl.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            hl.setNestedScrollingEnabled(true);
            int padV = Math.round(6f * main.getResources().getDisplayMetrics().density);
            hl.setClipToPadding(false);
            hl.setPaddingRelative(0, padV, 0, padV);
            hl.setAdapter(main.historyAdapter = new HistoryAdapter(main, main.navigation.historyFor(main.lastPaneSelected == 1)));
            hl.setOnItemClickListener((parent, view, position, id) -> {
                try {
                    if (main.bookmarksUI.handleHistoryItemClick(position)) return;
                    NavigationHistoryEntry entry = main.historyAdapter.getItem(position);
                    if (entry == null) return;
                    main.navigation.jumpTo(entry, main.lastPaneSelected == 1);
                    closeBookmarksDrawer(main);
                } catch (Exception ignored) {
                }
            });
            hl.setOnItemLongClickListener((parent, view, position, id) -> {
                try {
                    return main.bookmarksUI.handleHistoryItemLongClick(position, view);
                } catch (Exception ignored) {
                    return false;
                }
            });
            main.historyList = hl;
            main.bookmarksUI.setup(hl);
        } catch (Exception ignored) {
            // Stay marked: callers null-guard, so a half-built drawer still opens instead of retry-janking.
        }
    }

    static void closeBookmarksDrawer(MainActivity main) {
        main.bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
        main.isBookmarksDrawerOpen = false;
        if (main.bookmarksUI != null) {
            main.bookmarksUI.setDrawerVisible(false);
            main.bookmarksUI.exitOrganizeModeIfActive();
            main.bookmarksUI.exitHistoryBatchModeIfActive();
        }
    }

    static void setBookmarksDrawerDraggable(MainActivity main, boolean draggable) {
        if (main.bottomSheetBehavior != null) {
            main.bottomSheetBehavior.setDraggable(draggable);
        }
    }
}
