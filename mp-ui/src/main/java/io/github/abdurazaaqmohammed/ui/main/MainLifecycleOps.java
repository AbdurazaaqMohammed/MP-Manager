package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.main.ArchiveSaveRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuListingCache;
import io.github.abdurazaaqmohammed.ui.files.BookmarkShortcuts;
import io.github.abdurazaaqmohammed.ui.system.ToolLauncher;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.ui.system.BatteryMonitorHelper;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.codehasan.colorpicker.services.ColorPickerService;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;


import static io.github.abdurazaaqmohammed.util.io.FileUtils.doesNotHaveStoragePerm;

import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.GravityCompat;

import androidx.recyclerview.widget.RecyclerView;



import java.io.File;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;

public final class MainLifecycleOps {
    private final MainActivity main;

    MainLifecycleOps(MainActivity activity) {
        this.main = activity;
        notificationPermissionLauncher =
                main.registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                    Runnable continuation = notificationPermissionContinuation;
                    notificationPermissionContinuation = null;
                    if (continuation != null) continuation.run();
                });
        colorPickerLauncher = main.registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() == main.RESULT_OK) {
                Intent serviceIntent = new Intent(main, ColorPickerService.class)
                .putExtra(ColorPickerService.EXTRA_RESULT_CODE, result.getResultCode())
                .putExtra(ColorPickerService.EXTRA_RESULT_DATA, result.getData());
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) main.startForegroundService(serviceIntent);
                else main.startService(serviceIntent);
            } else {
                MpFeedback.show(main, main.rss.getString(R.string.screen_capture_permission_needed_for_color_picker), main.findViewById(R.id.bottomBar));
            }});
    }

    void startActivityForResult(Intent intent, int requestCode, @Nullable Bundle options) {
        if (main.trackingDrawerLaunch) {
            main.drawerLaunchedActivity = true;
        }
    }

    void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        if (requestCode == 0) {
            if (doesNotHaveStoragePerm(main)) MpFeedback.show(main, main.getString(R.string.storage_perm_needed), main.findViewById(R.id.bottomBar));
            else main.recreate();
        }
    }

    void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == 9021) {
            if (resultCode == main.RESULT_OK && data != null && data.getData() != null
                    && main.overlayImageCallback != null) {
                main.overlayImageCallback.onImagePicked(data.getData());
            }
            return;
        }
        if (resultCode == 0) if (doesNotHaveStoragePerm(main)) {
            MpFeedback.show(main, main.getString(R.string.storage_perm_needed), main.findViewById(R.id.bottomBar));
        } else {
            // Editor was closed without returning a modified file (back press or discard in
            // ARSC/text/dex editors). Refresh in place; recreate() drops the user at home.
            try {
                main.refreshPaneAfterChange(main.lastPaneSelected == 1, null);
            } catch (Exception ignored) {
            }
        }
        else {
            boolean pane1 = main.lastPaneSelected == 1;
            if (requestCode == 11 && resultCode == main.RESULT_OK) {
                String dirToLoad = data.getStringExtra("dirToLoad");
                if (dirToLoad == null && data.getData() != null) {
                    dirToLoad = data.getData().toString();
                }
                if (dirToLoad != null) {
                    main.pendingDirToLoad = dirToLoad;
                }
                String highlight = data.getStringExtra("highlightName");
                if (highlight != null) {
                    main.pendingHighlightName = highlight;
                }
            } else if(requestCode == 757 || resultCode == 757) {
                if (data == null || data.getData() == null) return;
                String zipEntryPath = data.getStringExtra("zipEntryPath");
                String zipFilePath = data.getStringExtra("zipFilePath");
                if (zipFilePath != null || zipEntryPath != null) {
                    main.handleModifiedFileResult(data.getData(), zipEntryPath, zipFilePath);
                } else {
                    File modified = new File(data.getData().getPath());
                    // An editor that returns nothing but the staged file (the dex editor among
                    // them) still has to offer the "update the archive?" prompt. Resolve the
                    // archive from the staging dir first; fall back to the source pane.
                    File stagedArchive = io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway()
                            .archiveForStagedFile(modified.getPath());
                    if (stagedArchive != null) {
                        main.handleModifiedFileResult(data.getData(), null, stagedArchive.getAbsolutePath());
                    } else if (main.isStagedEditPath(modified) && main.paneFolderIsEditableArchive(pane1)) {
                        main.handleModifiedFileResult(data.getData(), null, null);
                    } else {
                        UiPortsEditor.dexWorkspaceRepository().finishResult(modified);
                        main.highlightAndFocusItem(pane1, modified.getName());
                    }
                }
            }
        }
    }

    void onConfigurationChanged(@NonNull Configuration newConfig) {
        // Bar cell width depends on window width; not recreated for orientation because MainActivity handles configuration changes.
        main.handler.post(() -> {
            try {
                main.refreshBottomBar();
            } catch (Exception ignored) {
            }
        });
        if (main.systemTheme) {
            int currentNightMode = newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK;
            if (currentNightMode == Configuration.UI_MODE_NIGHT_YES) {
                if (main.theme != R.style.Theme_MyApp_Dark) {
                    // BaseActivity re-applies the SYSTEM_DEFAULT plugin on recreate.
                    main.theme = R.style.Theme_MyApp_Dark;
                    main.recreate();
                }
            } else if (currentNightMode == Configuration.UI_MODE_NIGHT_NO) {
                if (main.theme != R.style.Theme_MyApp_Light) {
                    main.theme = R.style.Theme_MyApp_Light;
                    main.recreate();
                }
            }
        }
    }

    void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putFloat(PaneSplitController.STATE_PANE_SPLIT_RATIO,
                main.paneSplitController != null ? main.paneSplitController.paneSplitRatio() : PaneSplitController.DEFAULT_PANE_SPLIT_RATIO);
        try {
            // Network sessions cannot survive process recreation; never restore their synthetic paths as local files.
            if (main.pane1Folder != null && !(main.pane1Folder instanceof RemoteFile) && !(main.pane1Folder instanceof FTPFileWrapper))
                outState.putString("pane1_path", main.pane1Folder.getAbsolutePath());
            if (main.pane2Folder != null && !(main.pane2Folder instanceof RemoteFile) && !(main.pane2Folder instanceof FTPFileWrapper))
                outState.putString("pane2_path", main.pane2Folder.getAbsolutePath());
            outState.putInt("last_pane", main.lastPaneSelected);
            try {
                RecyclerView p1 = main.findViewById(R.id.listViewPane1);
                if (p1 != null && p1.getAdapter() instanceof MainFilesArrayAdapter a1 && a1.isInZip) {
                    outState.putBoolean("pane1_in_zip", true);
                    outState.putString("pane1_zip_path", a1.currentZipPath);
                }
                RecyclerView p2 = main.findViewById(R.id.listViewPane2);
                if (p2 != null && p2.getAdapter() instanceof MainFilesArrayAdapter a2 && a2.isInZip) {
                    outState.putBoolean("pane2_in_zip", true);
                    outState.putString("pane2_zip_path", a2.currentZipPath);
                }
            } catch (Exception ignored) {
            }
        } catch (Exception ignored) {
        }
    }

    void onPause() {
        BatteryMonitorHelper.stopBatteryMonitor(main.handler, main.batteryTicker);
        if (main.sidebar != null) main.sidebar.setDrawerVisible(false);
        if (main.rightMenu != null) main.rightMenu.setDrawerVisible(false);
        if (main.bookmarksUI != null) main.bookmarksUI.setDrawerVisible(false);
        main.updates.unregister();
        UiStorePort.Store settings = UiPortsPrefs.uiStore()
                        .open(main.getPackageName() + "_preferences");
        UiStorePort.Store.Editor editor = settings.edit()
                .putBoolean("systemTheme", main.systemTheme)
                .putBoolean("checkForUpdates", main.checkForUpdates)
                .putInt("theme", main.theme);
        try {
            RecyclerView pane1View = main.findViewById(R.id.listViewPane1);
            if (pane1View != null && pane1View.getAdapter() instanceof MainFilesArrayAdapter adapter1) {
                Set<Integer> selected1 = new HashSet<>(adapter1.selectedPositions);
                editor.putStringSet("pane1_selected", selected1.stream().map(String::valueOf).collect(Collectors.toSet()));
            }
        } catch (Exception ignored) {}
        
        try {
            RecyclerView pane2View = main.findViewById(R.id.listViewPane2);
            if (pane2View != null && pane2View.getAdapter() instanceof MainFilesArrayAdapter adapter2) {
                Set<Integer> selected2 = new HashSet<>(adapter2.selectedPositions);
                editor.putStringSet("pane2_selected", selected2.stream().map(String::valueOf).collect(Collectors.toSet()));
            }
        } catch (Exception ignored) {}
        
        editor.apply();
        main.persistDirtyPaneState();
    }

    void onStop() {
        main.needsRefreshOnResume = true;
        main.persistDirtyPaneState();
        if (main.sidebar != null) main.sidebar.setDrawerVisible(false);
        if (main.rightMenu != null) main.rightMenu.setDrawerVisible(false);
        if (main.bookmarksUI != null) main.bookmarksUI.setDrawerVisible(false);
        if (main.pendingBackgroundDrawerClose != 0) {
            int gravity = main.pendingBackgroundDrawerClose;
            main.pendingBackgroundDrawerClose = 0;
            DrawerFlowOps.closeDrawerByGravity(main, gravity, false);
        }
    }

    void onNewIntent(Intent intent) {
        // FLAG_ACTIVITY_CLEAR_TOP from the share entry reuses this instance;
        // without this, getIntent() in onResume would keep the old extras and
        // a locate request would be silently dropped.
        try {
            main.setIntent(intent);
        } catch (Exception ignored) {
        }
        main.backExitsShare = intent != null
                && intent.getBooleanExtra(main.EXTRA_BACK_EXITS_SHARE, false);
        main.checkPendingEditorResult(intent);
        io.github.abdurazaaqmohammed.mcp.McpAutoStart.startIfEnabled(main);
    }

    void onResume() {
        if (main.uiAnalysisFlow != null) main.uiAnalysisFlow.onResume();
        if (main.pendingBackgroundDrawerClose != 0) {
            int gravity = main.pendingBackgroundDrawerClose;
            main.pendingBackgroundDrawerClose = 0;
            DrawerFlowOps.closeDrawerByGravity(main, gravity, true);
        }
        main.checkPendingEditorResult(main.getIntent());
        // Bottom bar button layout may have been edited in Settings.
        try {
            main.refreshBottomBar();
        } catch (Exception ignored) {
        }
        main.isBackPressedToExit = false;
        main.handler.removeCallbacks(main.resetExitPrompt);
        // Toolbar hook entries may have changed (install/uninstall while away).
        try {
            main.refreshPluginToolbarButton();
        } catch (Exception ignored) {
        }
        if (main.drawerLayout != null && main.drawerLayout.isDrawerOpen(GravityCompat.END)) {
            main.isRightDrawerOpen = true;
            BatteryMonitorHelper.startBatteryMonitor(main.handler, main.batteryTicker, main, main.batteryMonitorText);
            main.refreshRightMenuDrawer();
            if (main.rightMenu != null) main.rightMenu.setDrawerVisible(true);
        } else {
            main.isRightDrawerOpen = false;
            BatteryMonitorHelper.stopBatteryMonitor(main.handler, main.batteryTicker);
            if (main.rightMenu != null) main.rightMenu.setDrawerVisible(false);
        }
        if (main.sidebar != null) {
            boolean leftOpen = main.drawerLayout != null && main.drawerLayout.isDrawerOpen(GravityCompat.START);
            main.isSidebarDrawerOpen = leftOpen;
            main.sidebar.setDrawerVisible(leftOpen);
        }
        if (main.bookmarksUI != null) {
            main.bookmarksUI.setDrawerVisible(main.isBookmarksDrawerOpen);
        }
        main.CURRENT = new WeakReference<>(main);
        // Pane highlight style may have changed in Settings.
        try {
            main.refreshVisibleFileLists();
            main.paneHighlight.attach();
            main.paneHighlight.reload();
        } catch (Exception ignored) {
        }
        try {
            main.applyNavButtons(main.lastCanGoBack, main.lastCanGoForward);
            RecyclerView.Adapter<?> cur = main.getCurrentPane().getAdapter();
            BottomBarLongPressHelper.applyBottomButtonEnabled(main, R.id.syncPaneButton,
                    cur instanceof MainFilesArrayAdapter || cur instanceof RemoteFilesArrayAdapter,
                    BottomBarButtonId.SYNC);
            main.updateArchiveSaveButtons();
        } catch (Exception ignored) {
        }
        try {
            main.updates.register();
        } catch (Exception ignored) {
        }
        try {
            main.paneStateOps.refreshSidebarAsync(main.getSidebarSectionOrder());
        } catch (Exception ignored) {
        }
        // Returning from editors/viewers/background may leave listings stale.
        // Invalidate elevated caches once after onStop -> onResume, then issue
        // a single async reload of both panes preserving scroll position.
        try {
            if (main.needsRefreshOnResume) {
                main.needsRefreshOnResume = false;
                for (boolean p1 : new boolean[]{true, false}) {
                    File f = main.paneFolder(p1);
                    if (f != null) {
                        String p = f.getAbsolutePath();
                        ShizukuListingCache.invalidatePath(p);
                        PrivilegeManager.Root.invalidatePath(main, p);
                    }
                }
            }
            main.refreshAllPanes();
        } catch (Exception ignored) {
        }
        // Handled AFTER refreshAllPanes: that refresh re-lists any existing
        // pane folder and bumps paneLoadGen1, which would silently cancel a
        // locate or shared-archive load started before it on warm launches.
        try {
            // Shared-entry "Archive viewer": browse the archive itself in pane 1
            // instead of locating its parent folder. locatePath was set alongside
            // it only to put startup into locate mode (pane 1 left for here).
            String openArchive = main.getIntent() == null ? null : main.getIntent().getStringExtra("openArchivePath");
            if (openArchive != null && !openArchive.isEmpty()) {
                try {
                    main.getIntent().removeExtra("openArchivePath");
                } catch (Exception ignored) {
                }
                try {
                    main.getIntent().removeExtra("locatePath");
                } catch (Exception ignored) {
                }
                main.openSharedArchiveInPane1(openArchive);
            }
            String locate = main.getIntent() == null || main.getIntent().hasExtra(BookmarkShortcuts.EXTRA_PATH)
                    ? null : main.getIntent().getStringExtra("locatePath");
            if (locate != null && !locate.isEmpty()) {
                try {
                    main.getIntent().removeExtra("locatePath");
                } catch (Exception ignored) {
                }
                File target = new File(locate);
                boolean isDir = PrivilegeManager.Files.isDirectory(main, target.getAbsolutePath());
                boolean isFile = !isDir && (PrivilegeManager.Files.isFile(main, target.getAbsolutePath()) || target.getParentFile() != null);
                File folder = isFile ? target.getParentFile() : target;
                boolean reachable = folder != null && (folder.exists()
                        || PrivilegeManager.Files.exists(main, folder.getAbsolutePath()));
                if (reachable) {
                    main.paneStateOps.setSelectedPane(1);
                    final String itemName = isFile ? target.getName() : null;
                    final String loadedLabel = SafFile.displayPathOf(SafFs.wrap(target));
                    main.loadFolderInPaneAsync(folder, true, true, () -> {
                        if (itemName != null) {
                            main.locateDiffOps.markGreen(true, itemName);
                            boolean syncOther = main.isSameLocationInPanes();
                            if (syncOther) main.locateDiffOps.markGreen(false, itemName);
                            RecyclerView rv1 = main.paneView(true);
                            if (rv1 != null && rv1.getAdapter() != null) rv1.getAdapter().notifyDataSetChanged();
                            if (syncOther) {
                                RecyclerView rv2 = main.paneView(false);
                                if (rv2 != null && rv2.getAdapter() != null) rv2.getAdapter().notifyDataSetChanged();
                            }
                            main.handler.postDelayed(() -> main.focusFirstItem(true, Collections.singletonList(itemName)), 120);
                            if (syncOther) {
                                main.handler.postDelayed(() -> main.focusFirstItem(false, Collections.singletonList(itemName)), 120);
                            }
                        }
                        MpFeedback.show(main, main.rss.getString(R.string.loaded_X, loadedLabel), main.findViewById(R.id.bottomBar));
                    });
                } else {
                    MpFeedback.show(main, main.rss.getString(R.string.cannot_open_item), main.findViewById(R.id.bottomBar));
                    main.ensurePaneNotBlank(true);
                }
            }
        } catch (Exception ignored) {
        }
        try {
            if (main.pendingDirToLoad != null) {
                String toLoad = main.pendingDirToLoad;
                String toHighlight = main.pendingHighlightName;
                main.pendingDirToLoad = null;
                main.pendingHighlightName = null;
                boolean p1 = main.lastPaneSelected == 1;
                main.paneStateOps.setSelectedPane(p1 ? 1 : 2);
                main.loadFolderInPaneAsync(new File(toLoad), p1, true, toHighlight != null ? () -> {
                    main.handler.postDelayed(() -> main.highlightAndFocusItem(p1, toHighlight), 150);
                } : null);
            }
        } catch (Exception ignored) {
        }
        // A provider location picked in the Documents providers screen. Handled
        // AFTER refreshAllPanes: that refresh re-lists the stale pane folders,
        // and because every load is generation-guarded, the last one submitted
        // wins - opening the tree first meant the plain reload silently
        // cancelled it.
        try {
            String safTree = main.getIntent() == null ? null : main.getIntent().getStringExtra("safTree");
            if (safTree != null && !safTree.isEmpty()) {
                try {
                    main.getIntent().removeExtra("safTree");
                } catch (Exception ignored) {
                }
                main.openSafTree(safTree);
            }
        } catch (Exception ignored) {
        }
        try {
            main.fileSearch.onActivityResume();
        } catch (Exception ignored) {
        }
        main.openBookmarkShortcut();
        // Keep long-press folder shortcuts in sync with bookmark edits. The
        // digest guard makes this a cheap no-op unless the folder set changed.
        io.github.abdurazaaqmohammed.ui.files.FolderShortcuts.refresh(main);
        Intent toolIntent = main.getIntent();
        String requestedTool = toolIntent == null ? null : toolIntent.getStringExtra(
                ToolLauncher.EXTRA_MAIN_TOOL);
        if (requestedTool != null) {
            toolIntent.removeExtra(ToolLauncher.EXTRA_MAIN_TOOL);
            main.handler.post(() -> {
                if (!main.isFinishing() && !main.isDestroyed()) {
                    ToolLauncher.open(main, requestedTool);
                }
            });
        }
        FirstRunSetupHelper.maybeRun(main);
    }

    void onDestroy() {
        io.github.abdurazaaqmohammed.re.api.ReHostHolder.unbind();
        FirstRunSetupHelper.onHostDestroyed(main);
        if (main.legacyResetDialog != null && main.legacyResetDialog.isShowing()) {
            main.legacyResetDialog.dismiss();
        }
        main.legacyResetDialog = null;
        if (main.uiAnalysisFlow != null) main.uiAnalysisFlow.onDestroy();
        BatteryMonitorHelper.stopBatteryMonitor(main.handler, main.batteryTicker);
        // Drop any in-flight background listing so it never touches dead views.
        main.invalidatePaneLoad(true);
        main.invalidatePaneLoad(false);
        main.network.close();
        main.ftp.close();
        // Shared pools must never be shut down. The invalidatePaneLoad calls
        // above regenerate the generation tokens, so late results drop on arrival.
        try {
            File cache = main.getCacheDir();
            File[] kids = cache.listFiles();
            if (kids != null) {
                for (File k : kids) {
                    if (java.util.Arrays.asList("root_staging", "pack-downloads", "cortex-download").contains(k.getName())
                            || (k.getName().equals(ArchiveStagingStore.STAGING_DIR_NAME)
                                    && (ArchiveSaveRules.defaultInstance.needsAttention(main.uiPrefs().deferredArchiveSave(), ArchiveStagingStore.hasAnyDirtySession())))) {
                        continue;
                    }
                    FileUtils.deleteTree(k, null);
                }
            }
        } catch (Exception ignored) {
        }
        main.sidebar.unregister();
        // Keep PackageMonitoringService running when Android destroys this
        // Activity, so a UI Analysis session survives task removal. The
        // overlay, the notification, and the full exit path stop it.
        if (isServiceBound) {
            try {
                main.unbindService(serviceConnection);
            } catch (RuntimeException ignored) {
                // The connection is already gone after a relaunch.
            }
            isServiceBound = false;
        }
    }

    Runnable notificationPermissionContinuation;

    final ActivityResultLauncher<String> notificationPermissionLauncher;

    boolean isServiceBound = false;

    final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            isServiceBound = true;
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            // Keep the binding flag until unbindService runs.
        }
    };

    final ActivityResultLauncher<Intent> colorPickerLauncher;

    public void refreshMinimizedProcessesUi() {
        main.refreshRightMenuDrawer();
        main.sidebar.updateMinimizedProcessesVisibility();
    }

    public void offerOuterUpdate(File zipFile, boolean pane1) {
        try {
            main.apkResults.offerOuterUpdate(zipFile, pane1);
        } catch (Exception ignored) {
        }
    }
}
