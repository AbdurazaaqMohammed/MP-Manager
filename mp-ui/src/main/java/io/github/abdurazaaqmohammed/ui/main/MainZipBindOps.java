package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.files.NavigationHistoryEntry;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import io.github.abdurazaaqmohammed.util.io.ArchiveLocationDisplay;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.main.ZipListingOps.ZipRead;
import android.view.MenuItem;
import android.view.View;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.snackbar.Snackbar;
import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;


public final class MainZipBindOps {
    private final MainActivity main;

    MainZipBindOps(MainActivity activity) {
        this.main = activity;
    }

    void bindZipFolder(ZipRead read, File zipFile, String path, boolean pane1, boolean addToHistory) {
        main.setPaneBuildType(pane1, null);
        List<ZipEntryInfo> entries = read.entries();
        ZipEntryInfo parent = read.parent();
        if (pane1) {
            main.currentPane1ZipEntries = entries;
            main.pane1Folder = zipFile;
        } else {
            main.currentPane2ZipEntries = entries;
            main.pane2Folder = zipFile;
        }
        if (addToHistory) {
            ArchiveParent ap = zipFile == null ? null : main.archiveParentOf(zipFile.getAbsolutePath());
            if (ap != null && ap.outerZip() != null) {
                main.navigation.updateCurrentZipPath(pane1, ap.outerZip(), ap.parentDir());
            }
            main.pushNavigationHistory(pane1, new NavigationHistoryEntry(zipFile, true, path));
        }
        if (pane1 == (main.lastPaneSelected == 1)) main.paneStateOps.setCurrentFolder(ArchiveLocationDisplay.format(zipFile, path), entries);
        RecyclerView pane = main.paneView(pane1);
        if (pane != null) {
            boolean isCurrentPane = pane1 ? main.lastPaneSelected == 1 : main.lastPaneSelected == 2;
            pane.setAdapter(new MainFilesArrayAdapter(main, entries.toArray(new ZipEntryInfo[0]), parent, pane1, true, path, read.archiveMutable()));
            boolean hasRealEntry = false;
            for (ZipEntryInfo z : entries) {
                if (z != null && z.getFullPath() != null) {
                    hasRealEntry = true;
                    break;
                }
            }
            updatePaneEmptyState(pane1, !hasRealEntry);
            main.playPaneTransition(pane, pane1);
            // Fresh listing = no selection in this pane; sync the bottom bar if it's current.
            if (isCurrentPane) main.multiSelect.setMultiSelectModeUI(false);
            main.paneStateOps.markInitialPaneLoaded(pane1);
            main.updateNavigationButtons();
        }
        maybeShowArchivePasswordNotice(read, zipFile, pane1);
    }

    void clearArchivePasswordNotice(boolean pane1) {
        if (pane1) main.pane1PasswordNoticeArchive = null;
        else main.pane2PasswordNoticeArchive = null;
        if (main.activeArchivePasswordSnackbar != null) {
            try {
                main.activeArchivePasswordSnackbar.dismiss();
            } catch (Exception ignored) {
            }
            main.activeArchivePasswordSnackbar = null;
        }
    }

    void maybeShowArchivePasswordNotice(ZipRead read, File zipFile, boolean pane1) {
        if (zipFile == null || !read.passwordProtected()) {
            clearArchivePasswordNotice(pane1);
            return;
        }
        String archiveKey = zipFile.getAbsolutePath() + ":" + zipFile.lastModified() + ":" + zipFile.length();
        String prev = pane1 ? main.pane1PasswordNoticeArchive : main.pane2PasswordNoticeArchive;
        if (ArchiveBrowseUtil.getCachedPassword(zipFile) != null) {
            if (pane1) main.pane1PasswordNoticeArchive = archiveKey;
            else main.pane2PasswordNoticeArchive = archiveKey;
            return;
        }
        if (archiveKey.equals(prev)) return;
        if (pane1) main.pane1PasswordNoticeArchive = archiveKey;
        else main.pane2PasswordNoticeArchive = archiveKey;

        View anchorRoot = main.findViewById(R.id.drawer_layout);
        if (anchorRoot == null) anchorRoot = main.findViewById(android.R.id.content);
        if (anchorRoot == null) return;
        if (main.activeArchivePasswordSnackbar != null) {
            try {
                main.activeArchivePasswordSnackbar.dismiss();
            } catch (Exception ignored) {
            }
        }
        Snackbar sb = Snackbar.make(anchorRoot, R.string.archive_password_protected_notice, Snackbar.LENGTH_LONG);
        View bottomBar = main.findViewById(R.id.bottomBar);
        if (bottomBar != null) sb.setAnchorView(bottomBar);
        sb.setAction(R.string.enter, v -> AppExecutors.io().execute(() -> {
            try {
                boolean unlocked = ArchivePasswordPrompt.promptAndCache(main, zipFile);
                if (unlocked) {
                    AppExecutors.runOnUiIfAlive(main, () ->
                            MpFeedback.show(main, main.getString(R.string.password_saved_for_session), main.findViewById(R.id.bottomBar)));
                }
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(main, () -> {
                    if (!main.isFinishing() && !main.isDestroyed()) new ErrorUtil(main).showError(e);
                });
            }
        }));
        main.activeArchivePasswordSnackbar = sb;
        sb.show();
    }

    void updatePaneEmptyState(boolean pane1, boolean empty) {
        View emptyView = main.findViewById(pane1 ? R.id.emptyPane1 : R.id.emptyPane2);
        if (emptyView != null) {
            emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
    }


    void showHiddenFilesMenu(View anchor) {
        UiStorePort.Store prefs = UiPortsPrefs.uiStore()
                        .open(main.getPackageName() + "_preferences");
        RecyclerView.Adapter a = main.getCurrentPane().getAdapter();
        PopupMenus.show(anchor, menu -> {
            MenuItem sysItem = menu.add(0, 1, 0, main.getString(R.string.menu_show_system_hidden));
            sysItem.setCheckable(true).setChecked(prefs.getBoolean("show_system_hidden", false));
            MenuItem manItem = menu.add(0, 2, 0, main.getString(R.string.menu_show_manual_hidden));
            manItem.setCheckable(true).setChecked(prefs.getBoolean("show_manually_hidden", false));
            if (a instanceof MainFilesArrayAdapter adapter) {
                MenuItem hideSel = menu.add(0, 3, 0, main.getString(R.string.menu_hide_selected));
                hideSel.setEnabled(adapter.isMultiSelectMode());
                menu.add(0, 4, 0, main.getString(R.string.edit_hidden_files)).setIcon(R.drawable.baseline_drive_file_rename_outline_24);
            }
        }, item -> {
            switch (item.getItemId()) {
                case 1: {
                    boolean isChecked = !item.isChecked();
                    item.setChecked(isChecked);
                    prefs.edit().putBoolean("show_system_hidden", isChecked).apply();
                    main.reloadCurrentFolder();
                    break;
                }
                case 2: {
                    boolean isChecked = !item.isChecked();
                    item.setChecked(isChecked);
                    prefs.edit().putBoolean("show_manually_hidden", isChecked).apply();
                    main.reloadCurrentFolder();
                    break;
                }
                case 3: {
                    if (a instanceof MainFilesArrayAdapter adapter) {
                        Set<String> manualHidden = new HashSet<>(prefs.getStringSet("manually_hidden_files", new HashSet<>()));
                        for (Object obj : adapter.getSelectedFiles()) {
                            if (obj instanceof File)
                                manualHidden.add(((File) obj).getPath());
                            else if (obj instanceof ZipEntryInfo)
                                manualHidden.add(((ZipEntryInfo) obj).getFullPath());
                        }
                        prefs.edit().putStringSet("manually_hidden_files", manualHidden).apply();
                        adapter.clearSelection();
                        main.reloadCurrentFolder();
                    }
                    break;
                }
                case 4:
                    main.showEditHiddenFilesDialog();
                    break;
            }
            return true;
        });
    }

    public boolean locateZipEntryInPane(File zipFile, String entryFullPath,
                                        boolean targetPane1, boolean selectTargetPane) {
        return main.locateDiffOps.locateZipEntryInPane(zipFile, entryFullPath, targetPane1, selectTargetPane);
    }
}
