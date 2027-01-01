package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuListingCache;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;



import android.os.Looper;


import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;



import java.io.File;
import java.util.HashSet;
import java.util.Set;

import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.domain.main.FolderAnimRules;
import io.github.abdurazaaqmohammed.domain.main.StartupRestoreRules;

final class MainPaneRefreshOps {
    private final MainActivity main;

    MainPaneRefreshOps(MainActivity activity) {
        this.main = activity;
    }

    void reloadCurrentFolder() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.handler.post(main::reloadCurrentFolder);
            return;
        }
        // reloadPane already cascades to the other pane when both show the same folder.
        reloadPane(main.lastPaneSelected == 1, true);
    }
    void refreshPane(boolean pane1) {
        // Refreshing a pane is an explicit intent on it: make it the active
        // pane so follow-up actions (up button, paste, back) target it.
        main.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
        main.clearGreen(true);
        main.clearGreen(false);
        main.locateDiffOps.clearDiffColors();
        try {
            ((SwipeRefreshLayout) main.findViewById(R.id.swipeRefreshPane1)).setRefreshing(false);
            ((SwipeRefreshLayout) main.findViewById(R.id.swipeRefreshPane2)).setRefreshing(false);
        } catch (Exception ignored) { }
        try {
            File currentFolder = main.paneFolder(pane1);
            if (currentFolder != null && FileIconLoader.isUserStorage(currentFolder.getAbsolutePath())) {
                main.store().invalidatePrefix(currentFolder);
            }
            PrivilegeManager.Root.invalidateListCache(main);
            if (currentFolder != null) {
                PrivilegeManager.Shizuku.invalidateListingTree(currentFolder.getAbsolutePath());
            }
        } catch (Exception ignored) { }
        markRefreshLoad(pane1, true);
        markRefreshLoad(!pane1, false);
        reloadOnePane(pane1, false);
        reloadOnePane(!pane1, false);
    }
    void markRefreshLoad(boolean pane1, boolean fadeRows) {
        if (pane1) {
            main.refreshGen1 = main.paneLoadGen1;
            main.refreshFade1 = fadeRows;
        } else {
            main.refreshGen2 = main.paneLoadGen2;
            main.refreshFade2 = fadeRows;
        }
    }
    boolean updateShownListing(RecyclerView pane, boolean pane1) {
        File folder = main.paneFolder(pane1);
        String location = folder == null ? "" : folder.getAbsolutePath();
        Set<String> entries = new HashSet<>();
        if (pane.getAdapter() instanceof MainFilesArrayAdapter adapter && adapter.isInZip) {
            location += "!" + adapter.currentZipPath;
            for (Object value : adapter.values) {
                if (value instanceof ZipEntryInfo entry) entries.add(entry.getFullPath());
            }
        } else {
            File[] files = pane1 ? main.currentPane1Files : main.currentPane2Files;
            if (files != null) {
                for (File file : files) entries.add(file.getName());
            }
        }
        boolean changed = !location.equals(pane1 ? main.shownLocation1 : main.shownLocation2)
                || !entries.equals(pane1 ? main.shownEntries1 : main.shownEntries2);
        if (pane1) {
            main.shownLocation1 = location;
            main.shownEntries1 = entries;
        } else {
            main.shownLocation2 = location;
            main.shownEntries2 = entries;
        }
        return changed;
    }
    void playPaneTransition(RecyclerView pane, boolean pane1) {
        boolean refresh = pane1 ? main.refreshGen1 == main.paneLoadGen1 : main.refreshGen2 == main.paneLoadGen2;
        boolean fadeRows = pane1 ? main.refreshFade1 : main.refreshFade2;
        if (pane1) main.refreshGen1 = -1;
        else main.refreshGen2 = -1;
        boolean changed = updateShownListing(pane, pane1);
        if (!(pane instanceof FastScrollerRecyclerView list)) {
            FolderTransitionAnimator.play(pane);
            return;
        }
        String mode = main.uiPrefs().folderAnim();
        switch (FolderAnimRules.defaultInstance
                .decide(refresh, mode)) {
            case CANCEL_AND_PLAY:
                list.cancelRowFadeIn();
                FolderTransitionAnimator.play(pane);
                return;
            case EARLY_RETURN:
                pane.animate().cancel();
                pane.setAlpha(1f);
                pane.setTranslationX(0f);
                pane.setTranslationY(0f);
                return;
            default:
                pane.animate().cancel();
                pane.setAlpha(1f);
                pane.setTranslationX(0f);
                pane.setTranslationY(0f);
                if (refresh ? fadeRows : changed) list.startRowFadeIn();
                return;
        }
    }
    void reloadPane(boolean pane1, boolean preserveScroll) {
        reloadOnePane(pane1, preserveScroll);
        reloadOnePane(!pane1, preserveScroll);
    }
    void syncOppositePaneIfSame(boolean sourcePane1, File folder, boolean isZip, String zipPath) {
        if (main.isSyncingOpposite) return;
        boolean targetPane1 = !sourcePane1;
        boolean same;
        if (isZip) {
            same = main.sameZipFolderShown(folder, zipPath, targetPane1);
        } else {
            same = main.samePlainFolderShown(folder, targetPane1);
        }
        if (same) {
            main.isSyncingOpposite = true;
            try {
                reloadOnePane(targetPane1, true);
            } finally {
                main.isSyncingOpposite = false;
            }
        }
    }
    void reloadOnePane(boolean pane1, boolean preserveScroll) {
        int[] saved = preserveScroll ? main.paneStateOps.capturePaneScroll(pane1) : null;
        RecyclerView pane = main.paneView(pane1);
        try {
            RecyclerView.Adapter<?> adapter = pane != null ? pane.getAdapter() : null;
            if (adapter instanceof MainFilesArrayAdapter filesAdapter) {
                File targetFolder = main.paneFolder(pane1);
                if (filesAdapter.isInZip) main.loadZipFolderInPane(targetFolder, filesAdapter.currentZipPath, pane1, false);
                else if (targetFolder != null) {
                    targetFolder = main.unwrapLocalFolder(targetFolder);
                    String targetPath = targetFolder.getAbsolutePath();
                    ShizukuListingCache.invalidatePath(targetPath);
                    PrivilegeManager.Root.invalidatePath(main, targetPath);
                    main.loadFolderInPaneAsync(targetFolder, pane1, false, saved != null ? () -> main.restorePaneScroll(pane1, saved) : null);
                }
            } else if (adapter instanceof FtpFilesArrayAdapter ftpAdapter && ftpAdapter.getItemCount() > 0)
                main.ftp.fetchFtpDirAndLoad(ftpAdapter.getItem(0).remoteParent(), pane1);
            else if (adapter instanceof RemoteFilesArrayAdapter remote)
                main.loadFolderInPane(remote.folder, pane1, false);
        } catch (Exception e) {
            new ErrorUtil(main).showError(e);
        }
        if (saved != null && pane != null && !(pane.getAdapter() instanceof MainFilesArrayAdapter)) main.restorePaneScroll(pane1, saved);
    }
    void reloadPaneAsync(boolean pane1, boolean preserveScroll) {
        final int[] saved = preserveScroll ? main.paneStateOps.capturePaneScroll(pane1) : null;
        try {
            RecyclerView pane = main.paneView(pane1);
            if (pane == null) return;
            RecyclerView.Adapter<?> adapter = pane.getAdapter();
            // The reload below rebuilds the adapter from the raw listing; if a
            // filter is active it must be re-applied once the new adapter is
            // bound, otherwise the filter box keeps its text but nothing is
            // filtered (seen after returning to the app from another one).
            Runnable afterBind = () -> {
                if (saved != null) main.restorePaneScroll(pane1, saved);
                try {
                    main.sortFilter.applyFilterToPaneIfAny(pane1);
                } catch (Exception ignored) {
                }
            };
            if (adapter instanceof MainFilesArrayAdapter filesAdapter) {
                if (filesAdapter.isInZip) {
                    File zipFile = main.paneFolder(pane1);
                    if (zipFile == null) return;
                    String zipPath = StartupRestoreRules.defaultInstance.zipPathOrDefault(filesAdapter.currentZipPath);
                    main.loadZipFolderInPane(zipFile, zipPath, pane1, false, afterBind);
                    return;
                }
                File folder = main.paneFolder(pane1);
                if (folder == null) return;
                folder = main.unwrapLocalFolder(folder);
                main.loadFolderInPaneAsync(folder, pane1, false, afterBind);
            } else if (adapter instanceof RemoteFilesArrayAdapter remote) {
                main.loadFolderInPane(remote.folder, pane1, false);
                main.sortFilter.applyFilterToPaneIfAny(pane1);
            } else if (adapter instanceof FtpFilesArrayAdapter) {
                reloadPane(pane1, preserveScroll);
                main.sortFilter.applyFilterToPaneIfAny(pane1);
            }
            // No adapter yet (cold start): nothing to refresh.
        } catch (Exception ignored) {
        }
    }
    void refreshPaneAfterChange(boolean pane1, String followName) {
        if (followName != null) {
            main.highlightAndFocusItem(pane1, followName);
        } else {
            reloadPane(pane1, true);
        }
    }
    void loadFtpFolderInPane(FTPFileWrapper folder, boolean pane1) {
        ArchiveExitGuardOps.guardPaneArchiveExit(main, pane1, null, () -> {
            main.invalidatePaneLoad(pane1);
            main.ftp.loadFtpFolderInPane(folder, pane1);
        });
    }
}
