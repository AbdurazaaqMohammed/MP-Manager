package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.ui.system.BatteryMonitorHelper;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;


import static io.github.abdurazaaqmohammed.util.io.FileUtils.doesNotHaveStoragePerm;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import androidx.recyclerview.widget.RecyclerView;



import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;

final class MainLifecycleOps {
    private final MainActivity main;

    MainLifecycleOps(MainActivity activity) {
        this.main = activity;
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
}
