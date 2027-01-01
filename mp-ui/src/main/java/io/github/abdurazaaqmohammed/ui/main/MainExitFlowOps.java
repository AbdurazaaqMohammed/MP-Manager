package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.ui.files.FtpController;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;



import android.os.Process;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;


import androidx.core.app.NotificationManagerCompat;
import androidx.core.view.GravityCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputLayout;



import io.github.abdurazaaqmohammed.domain.main.BackExitRules;
import io.github.abdurazaaqmohammed.domain.main.ExitConfirmRules;

final class MainExitFlowOps {
    private final MainActivity main;

    MainExitFlowOps(MainActivity activity) {
        this.main = activity;
    }

    void onBackPressed() {
        // Launched on top of another screen (e.g. App Manager locating a package):
        // pop this instance normally so the caller underneath becomes visible.
        // Skips the file-list go-up / double-press-to-exit handling below.
        if (main.getIntent() != null && main.getIntent().getBooleanExtra("back_pops_to_caller", false)) {
            main.superOnBackPressed();
            return;
        }
        // Same-pane paste mode ends on back before any navigation happens.
        if (main.samePanePaste.onBackPressed()) {
            main.updateBuildButtons();
            return;
        }
        RecyclerView.Adapter a = main.getCurrentPane().getAdapter();
        boolean isMainFiles = a instanceof MainFilesArrayAdapter;
        MainFilesArrayAdapter mainAdapter = isMainFiles ? (MainFilesArrayAdapter) a : null;
        ViewGroup topBar = main.findViewById(R.id.topBar);
        TextInputLayout filterBox = main.sortFilter.filterBarIfCreated();
        EditText filterBar = filterBox == null ? null : filterBox.getEditText();
        BackExitRules.BackAction backAction = BackExitRules.defaultInstance.decide(
                main.drawerLayout != null && main.drawerLayout.isDrawerOpen(GravityCompat.END),
                main.isSidebarDrawerOpen, main.isBookmarksDrawerOpen,
                filterBox != null && filterBox.getVisibility() == View.VISIBLE,
                isMainFiles, mainAdapter != null && mainAdapter.isMultiSelectMode(),
                mainAdapter != null && mainAdapter.isSearchResultsMode(), main.backExitsShare,
                UiPortsPrefs.appSettingsPrefs().backNavigatesFolders(), a instanceof RemoteFilesArrayAdapter);
        switch (backAction) {
            case CLOSE_END_DRAWER -> main.drawerLayout.closeDrawer(GravityCompat.END);
            case CLOSE_SIDEBAR_DRAWER -> DrawerFlowOps.closeSidebarDrawer(main);
            case CLOSE_BOOKMARKS_DRAWER -> main.closeBookmarksDrawer();
            case HIDE_FILTER_BAR -> {
                topBar.getChildAt(1).setVisibility(View.VISIBLE);
                filterBox.setVisibility(View.GONE);
                if (filterBar != null) filterBar.setText("");
            }
            case CLEAR_MULTI_SELECT -> mainAdapter.clearSelection();
            case CLEAR_SEARCH_RESULTS -> main.clearSearchResults(mainAdapter.pane1);
            case EXIT_SHARE_SESSION -> exitShareSession();
            case NAVIGATE_GO_UP -> {
                if (!mainAdapter.goUpOnBack()) handleBackToExit();
            }
            case GO_HOME_OR_EXIT -> handleBackToExit();
            case GO_UP_REMOTE -> ((RemoteFilesArrayAdapter) a).goUp();
            case GO_UP_FTP -> main.ftp.ftpParent(main.lastPaneSelected == 1);
        }
    }

    void exitShareSession() {
        if (ArchiveStagingStore.hasAnyDirtySession()) {
            main.guardAppExit(this::exitShareSession);
            return;
        }
        main.backExitsShare = false;
        try {
            if (main.getIntent() != null) main.getIntent().removeExtra(main.EXTRA_BACK_EXITS_SHARE);
        } catch (Exception ignored) {
        }
        // finish() pops MainActivity cleanly off the caller's task (e.g. Telegram/exteraGram
        // can host SharedEntryActivity + MainActivity inside its own task, where
        // moveTaskToBack(true) sent Telegram itself behind the launcher) and returns to the
        // previous app cleanly when running as its own task root. Never use finishAffinity().
        main.finish();
    }

    void handleBackToExit() {
        ExitConfirmRules.ExitDecision exitDecision = ExitConfirmRules.defaultInstance.decide(
                ArchiveStagingStore.hasAnyDirtySession(), main.isBackPressedToExit);
        switch (exitDecision) {
            case GUARD_DIRTY_EXIT -> main.guardAppExit(() -> {
                main.isBackPressedToExit = false;
                main.handler.removeCallbacks(main.resetExitPrompt);
                main.finishAffinity();
            });
            case CONFIRM_EXIT_NOW -> {
                main.handler.removeCallbacks(main.resetExitPrompt);
                main.finishAffinity();
            }
            case ARM_EXIT_PROMPT -> {
                main.isBackPressedToExit = true;
                MpFeedback.show(main, main.rss.getString(R.string.press_back_again_to_exit), main.findViewById(R.id.bottomBar));
                main.handler.postDelayed(main.resetExitPrompt, ExitConfirmRules.PROMPT_WINDOW_MS);
            }
        }
    }

    void exitApp() {
        if (main.isFinishing()) return;
        main.guardAppExit(this::performExitApp);
    }

    void performExitApp() {
        if (main.isFinishing()) return;
        // Cancel transfers and file operations first: this unwinds Java workers
        // and signals elevated shells before the process goes away.
        AppExitCoordinator.cancelProgress();
        AppExitCoordinator.stopCacheCleaner();
        // Player: release the MediaPlayer, then drop the foreground service and
        // its media notification.
        AppExitCoordinator.clearPlayerQueue();
        AppExitCoordinator.stopMusicService(main);
        // FTP server: the service only owns the notification; the server socket
        // lives in FtpController, so both must be torn down.
        AppExitCoordinator.stopFileServerServices(main);
        AppExitCoordinator.stopFtpServerSocket();
        AppExitCoordinator.closeFtpController(main.ftp);
        // MCP HTTP server foreground service.
        AppExitCoordinator.stopMcpServerService(main);
        // Logcat capture service (its reader can keep root/Shizuku pipes open).
        AppExitCoordinator.stopLogcatService(main);
        // Screen recording foreground service.
        AppExitCoordinator.stopScreenCapture(main);
        // Color picker overlay + media projection.
        AppExitCoordinator.stopColorPicker(main);
        // Layout inspector: stop its UsageStats polling and hide its notification.
        AppExitCoordinator.stopLayoutInspector();
        try {
            if (main.lifecycleOps.isServiceBound) {
                main.unbindService(main.lifecycleOps.serviceConnection);
                main.lifecycleOps.isServiceBound = false;
            }
        } catch (Exception ignored) {
        }
        AppExitCoordinator.stopPackageMonitoring(main);
        // Remote/SMB/WebDAV sessions and their worker pool.
        AppExitCoordinator.closeNetwork(main.network);
        AppExitCoordinator.unregisterUpdates(main.updates);
        // Remove every notification this app posted (progress, music, FTP, MCP,
        // logcat, screen capture, color picker, inspector, ...).
        try {
            NotificationManagerCompat.from(main).cancelAll();
        } catch (Exception ignored) {
        }
        AppExitCoordinator.cleanupStaging(main);
        main.finishAffinity();
        // Let onPause/onDestroy and service teardown run, then kill the process
        // so nothing can keep running in the background after "Exit".
        main.handler.postDelayed(() -> {
            Process.killProcess(Process.myPid());
            System.exit(0);
        }, 500);
    }

    void maybePromptLegacyBottomBarReset() {
        if (main.isFinishing() || main.isDestroyed()) return;
        if (main.legacyResetDialog != null && main.legacyResetDialog.isShowing()) return;
        if (!UiPortsPrefs.bottomBarItems().needsLegacyResetPrompt()) {
            UiPortsPrefs.bottomBarItems().markLegacyResetPromptHandled();
            return;
        }
        main.legacyResetDialog = main.dialogUtil.getDialogBuilder()
                .setTitle(R.string.bottom_bar_v2_reset_title)
                .setMessage(R.string.bottom_bar_v2_reset_message)
                .setCancelable(false)
                .setPositiveButton(R.string.bottom_bar_v2_reset_btn, (d, w) -> {
                    UiPortsPrefs.bottomBarItems().resetLegacyAndMarkHandled();
                    main.refreshBottomBar();
                })
                .setNegativeButton(R.string.bottom_bar_v2_keep_btn, (d, w) ->
                        UiPortsPrefs.bottomBarItems().markLegacyResetPromptHandled())
                .show();
    }
}
