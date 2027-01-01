package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.ui.files.NavigationHistoryEntry;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.io.SafFs;



import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;


import androidx.core.view.GravityCompat;
import androidx.recyclerview.widget.RecyclerView;



import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.main.TouchDispatchRules;

final class MainNavTouchOps {
    private final MainActivity main;

    MainNavTouchOps(MainActivity activity) {
        this.main = activity;
    }

    void setupNavigationButtons() {
        View backButton = main.findViewById(R.id.backButton);
        View forwardButton = main.findViewById(R.id.forwardButton);
        if (backButton != null) {
            BottomBarLongPressHelper.bindBottomLongPress(main, backButton, BottomBarButtonId.BACK);
            backButton.setOnClickListener(v -> main.navigation.navigateBack(main.lastPaneSelected == 1));
        }
        if (forwardButton != null) {
            BottomBarLongPressHelper.bindBottomLongPress(main, forwardButton, BottomBarButtonId.FORWARD);
            forwardButton.setOnClickListener(v -> main.navigation.navigateForward(main.lastPaneSelected == 1));
        }
        main.buildPane1Button = main.findViewById(R.id.buildPane1);
        main.buildPane2Button = main.findViewById(R.id.buildPane2);
        if (main.buildPane1Button != null) main.buildPane1Button.setOnClickListener(v -> BuildSaveFabOps.onBuildButtonClicked(main, true));
        if (main.buildPane2Button != null) main.buildPane2Button.setOnClickListener(v -> BuildSaveFabOps.onBuildButtonClicked(main, false));
        main.ensureArchiveSaveButtonViews();
        updateNavigationButtons();
    }

    boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_MENU) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                main.toggleRightMenuDrawer();
            }
            return true;
        }
        return main.superDispatchKeyEvent(event);
    }

    boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        boolean drawersClosed = !main.isBookmarksDrawerOpen && main.drawerLayout != null
                && !main.drawerLayout.isDrawerVisible(GravityCompat.START)
                && !main.drawerLayout.isDrawerVisible(GravityCompat.END);
        if (action == MotionEvent.ACTION_DOWN) {
            main.touchedPane = 0;
            main.paneSelectedOnGesture = false;
            if (drawersClosed) {
                Rect bounds = new Rect();
                for (int pane = 1; pane <= 2; pane++) {
                    View list = main.findViewById(pane == 1 ? R.id.listViewPane1 : R.id.listViewPane2);
                    if (list != null && list.getGlobalVisibleRect(bounds)
                            && bounds.contains((int) ev.getX(), (int) ev.getY())) {
                        main.touchedPane = pane;
                        main.paneTouchDownX = ev.getRawX();
                        main.paneTouchDownY = ev.getRawY();
                        int edgeGuardPx = TouchDispatchRules.defaultInstance.edgeGuardPx(main.getResources().getDisplayMetrics().density);
                        int screenWidth = main.getResources().getDisplayMetrics().widthPixels;
                        if (TouchDispatchRules.defaultInstance.isInteriorX(main.paneTouchDownX, edgeGuardPx, screenWidth)) {
                            // Switch immediately on interior touches; leave edge bezel for back/drawer swipes.
                            if (TouchDispatchRules.defaultInstance.shouldSwitchPane(main.lastPaneSelected, pane)) main.paneStateOps.setCurrentPane(pane);
                            main.multiSelect.onPaneTouched(pane);
                            main.paneSelectedOnGesture = true;
                        }
                        break;
                    }
                }
            }
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (TouchDispatchRules.defaultInstance.canCommitOnMove(main.touchedPane, main.paneSelectedOnGesture, drawersClosed)) {
                int touchSlop = android.view.ViewConfiguration.get(main).getScaledTouchSlop();
                float dx = Math.abs(ev.getRawX() - main.paneTouchDownX);
                float dy = Math.abs(ev.getRawY() - main.paneTouchDownY);
                if (TouchDispatchRules.defaultInstance.isVerticalSwipe(dx, dy, touchSlop)) {
                    int pane = main.touchedPane;
                    if (TouchDispatchRules.defaultInstance.shouldSwitchPane(main.lastPaneSelected, pane)) main.paneStateOps.setCurrentPane(pane);
                    main.multiSelect.onPaneTouched(pane);
                    main.paneSelectedOnGesture = true;
                }
            }
        } else if (TouchDispatchRules.defaultInstance.isResetAction(action)) {
            main.touchedPane = 0;
            main.paneSelectedOnGesture = false;
        }
        if (main.isBookmarksDrawerOpen && ev.getAction() == MotionEvent.ACTION_DOWN) {
            View drawer = main.findViewById(R.id.bookmarks_drawer);
            if (drawer != null && drawer.getVisibility() == View.VISIBLE) {
                Rect outRect = new Rect();
                drawer.getGlobalVisibleRect(outRect);
                if (!outRect.contains((int) ev.getRawX(), (int) ev.getRawY())) {
                    main.closeBookmarksDrawer();
                    return true;
                }
            }
        }
        boolean handled = main.superDispatchTouchEvent(ev);
        if (action == MotionEvent.ACTION_UP) {
            int pane = main.touchedPane;
            boolean alreadySelected = main.paneSelectedOnGesture;
            main.touchedPane = 0;
            main.paneSelectedOnGesture = false;
            if (TouchDispatchRules.defaultInstance.commitsPaneOnUp(pane, alreadySelected)) {
                if (TouchDispatchRules.defaultInstance.shouldSwitchPane(main.lastPaneSelected, pane)) main.paneStateOps.setCurrentPane(pane);
                main.multiSelect.onPaneTouched(pane);
            }
        }
        return handled;
    }

    void clearSearchResults(boolean pane1) {
        File dir = main.fileSearch.getLastSearchStartDir();
        if (dir == null) dir = main.paneFolder(pane1);
        main.loadFolderInPaneAsync(dir, pane1);
    }

    void updateNavigationButtons() {
        main.navigation.refreshButtons();
        main.updateBuildButtons();
    }

    void recordOpenedFileHistory(boolean pane1, File file) {
        if (file == null || file.isDirectory()) return;
        main.navigation.push(pane1, NavigationHistoryEntry.openedFile(file));
    }

    void openFile(File file, boolean pane1) {
        // Restored history entries can hold a plain File with a saf: path.
        // Wrap it so exists() and byte access go to the provider.
        file = file == null ? null : SafFs.wrap(file);
        if (file == null || !file.exists()) {
            MpFeedback.show(main, main.getString(R.string.invalid_file_path), main.findViewById(R.id.bottomBar));
            return;
        }
        RecyclerView rv = main.paneView(pane1);
        if (rv != null && rv.getAdapter() instanceof MainFilesArrayAdapter adapter) {
            adapter.getFileOpener().handleFileClick(file, file.getName());
        }
    }

    void applyNavButtons(boolean canGoBack, boolean canGoForward) {
        main.lastCanGoBack = canGoBack;
        main.lastCanGoForward = canGoForward;
        BottomBarLongPressHelper.applyBottomButtonEnabled(main, R.id.backButton, canGoBack, BottomBarButtonId.BACK);
        BottomBarLongPressHelper.applyBottomButtonEnabled(main, R.id.forwardButton, canGoForward, BottomBarButtonId.FORWARD);
        BottomBarLongPressHelper.applyBottomButtonEnabled(main, R.id.addButton,
                !(main.getCurrentPane().getAdapter() instanceof FtpFilesArrayAdapter),
                BottomBarButtonId.ADD);
    }

    void showHistory(List<NavigationHistoryEntry> history) {
        try {
            if (main.historyAdapter != null) {
                main.historyAdapter.setData(history);
            }
        } catch (Exception ignored) {
        }
    }
}
