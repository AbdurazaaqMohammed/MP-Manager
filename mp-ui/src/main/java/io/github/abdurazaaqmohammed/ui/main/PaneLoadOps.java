package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.apk.ApkBuildTypeDetector;
import io.github.abdurazaaqmohammed.ui.boot.BootInspectManager;
import io.github.abdurazaaqmohammed.ui.files.NavigationHistoryEntry;
import io.github.abdurazaaqmohammed.ui.files.network.NetworkController;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteEntry;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.files.network.SmbClient;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.ui.system.SystemImageMountManager;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import static io.github.abdurazaaqmohammed.util.io.FileUtils.doesNotHaveStoragePerm;
import android.net.Uri;
import android.os.Build;
import androidx.recyclerview.widget.RecyclerView;
import com.lilincpp.github.libezftp.EZFtpFile;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;

/** W-13 pass 3 (R24-R26+R28+R35): pane load cluster extracted from MainActivity. Collaborator holds back-ref {@code main}. Bodies byte-identical. */
final class PaneLoadOps {
    private final MainActivity main;

    PaneLoadOps(MainActivity activity) {
        this.main = activity;
    }

    public void loadFolderInPane(File folder, boolean pane1, boolean addToHistory) {
        File destZip = (folder != null
                && !(folder instanceof RemoteFile)
                && !(folder instanceof FTPFileWrapper)
                && !SafFs.isSaf(folder)
                && ArchiveUtil.isSupportedArchive(folder.getName())
                && !folder.isDirectory()) ? folder : null;
        ArchiveExitGuardOps.guardPaneArchiveExit(main, pane1, destZip, () -> loadFolderInPaneUnchecked(folder, pane1, addToHistory));
    }

    void loadFolderInPaneUnchecked(File folder, boolean pane1, boolean addToHistory) {
        invalidatePaneLoad(pane1);
        if (folder instanceof RemoteFile remote) {
            loadRemoteFolderUnchecked(remote, pane1, addToHistory);
            return;
        }
        if (folder instanceof FTPFileWrapper) {
            main.ftp.loadFtpFolderInPane((FTPFileWrapper) folder, pane1, addToHistory);
            return;
        }
        // A provider-backed location (a granted SAF tree): same pane, same
        // breadcrumb, different listing source.
        if (SafFs.isSaf(folder)) {
            loadSafFolderInPaneUnchecked(SafFs.wrap(folder), pane1, addToHistory);
            return;
        }
        if (ArchiveUtil.isSupportedArchive(folder.getName()) && !folder.isDirectory()) {
            main.loadZipFolderInPaneUnchecked(folder, "", pane1, addToHistory, null);
            return;
        }
        String folderPath = folder.getAbsolutePath();
        if ("/".equals(folderPath) || PathGuards.isRootOnlyPath(folderPath)
                || !folder.canRead() || PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(folder)
                || !isDirectLocalPath(folder, folderPath)) {
            loadFolderInPaneAsyncUnchecked(folder, pane1, addToHistory, null);
            return;
        }
        main.saveCurrentPaneScroll(pane1);
        String targetKey = folder == null ? null : "file:" + folder.getAbsolutePath();
        int[] saved = main.samePlainFolderShown(folder, pane1) ? main.capturePaneScroll(pane1) : main.paneStateOps.getSavedScrollForLocation(pane1, targetKey);
        if (!main.samePlainFolderShown(folder, pane1)) {
            main.clearGreen(pane1);
            if (!pane1) main.locateDiffOps.clearDiffColors();
        }
        File[] files = main.listPlainFolder(folder, pane1, pane1 ? main.paneLoadGen1 : main.paneLoadGen2);
        if (files == null) return;
        main.sortFilter.sortFiles(files, folder.getPath());
        main.setPaneBuildType(pane1, BuildSaveFabOps.isPlainLocalBuildFolder(folder)
                ? ApkBuildTypeDetector.detectDecompiledApkBuildType(files) : null);
        bindListedFolder(folder, files, pane1, addToHistory);
        if (saved != null) main.restorePaneScroll(pane1, saved);
    }

    boolean isDirectLocalPath(File folder, String path) {
        if (path == null || path.isEmpty()) return false;
        if (PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(path)) return false;
        if (path.equals("/sdcard") || path.startsWith("/storage/emulated/") || path.startsWith("/sdcard/")) {
            return true;
        }
        if (path.startsWith("/storage/")
                && !path.equals("/storage")
                && !path.startsWith("/storage/emulated")
                && !path.startsWith("/storage/self")
                && folder != null && folder.canRead()) {
            return true;
        }
        try {
            String filesRoot = main.getFilesDir().getAbsolutePath();
            String cacheRoot = main.getCacheDir().getAbsolutePath();
            if (path.equals(filesRoot) || path.startsWith(filesRoot + "/")
                    || path.equals(cacheRoot) || path.startsWith(cacheRoot + "/")) {
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * Opens a granted SAF tree in pane 1. Used by the Documents providers
     * screen, which only collects locations — browsing happens here, in the
     * pane, like any other folder.
     */
    public void openSafTree(String treeUri) {
        SafFs.init(main);
        final Uri uri;
        try {
            uri = Uri.parse(treeUri);
        } catch (Exception e) {
            MpFeedback.show(main, main.rss.getString(R.string.docs_error), main.findViewById(R.id.bottomBar));
            return;
        }
        main.listingExecutor.execute(() -> {
            final SafFile root = SafFs.treeRoot(uri);
            main.handler.post(() -> {
                try {
                    if (main.isFinishing() || main.isDestroyed()) return;
                    if (root == null) {
                        MpFeedback.show(main, main.rss.getString(R.string.docs_error), main.findViewById(R.id.bottomBar));
                        return;
                    }
                    loadFolderInPane(root, true, true);
                } catch (Exception ignored) {
                }
            });
        });
    }

    /**
     * Lists a provider-backed folder (a granted SAF tree or an exported
     * provider) into a pane. The query runs on the listing executor; the bind
     * is main-thread and generation-guarded, so navigating away mid-query
     * cannot overwrite a newer screen.
     */
    public void loadSafFolderInPane(File folder, boolean pane1, boolean addToHistory) {
        ArchiveExitGuardOps.guardPaneArchiveExit(main, pane1, null, () -> loadSafFolderInPaneUnchecked(folder, pane1, addToHistory));
    }

    void loadSafFolderInPaneUnchecked(File folder, boolean pane1, boolean addToHistory) {
        SafFs.init(main);
        if (!(folder instanceof SafFile)) return;
        final SafFile dir = (SafFile) folder;
        final long gen = pane1 ? main.paneLoadGen1 : main.paneLoadGen2;
        main.saveCurrentPaneScroll(pane1);
        final int[] saved = main.paneStateOps.getSavedScrollForLocation(pane1, "saf:" + dir.getAbsolutePath());
        main.listingExecutor.execute(() -> {
            final List<SafFile> children = SafFs.children(dir);
            main.handler.post(() -> {
                try {
                    if (main.isFinishing() || main.isDestroyed()) return;
                    if (gen != (pane1 ? main.paneLoadGen1 : main.paneLoadGen2)) return;
                    if (children == null) {
                        new ErrorUtil(main).showError(new IOException(main.getString(R.string.docs_error)));
                        return;
                    }
                    bindSafFolder(dir, children, pane1, addToHistory);
                } catch (Exception e) {
                    // A provider that answers with something unexpected must
                    // not take the whole file manager down with it.
                    new ErrorUtil(main).showError(e);
                }
                if (saved != null) main.restorePaneScroll(pane1, saved);
            });
        });
    }

    void bindSafFolder(SafFile folder, List<SafFile> children,
                               boolean pane1, boolean addToHistory) {
        main.setPaneBuildType(pane1, null);
        // The SAF pane uses the regular pane adapter: identical rows, the same
        // long-press menu and the same multi-select machinery. The documents
        // are SafFiles, which answer the File API and stream bytes on demand.
        SafFile[] files = children.toArray(new SafFile[0]);

        if (pane1) {
            main.currentPane1Files = files;
            main.pane1Folder = folder;
            if (addToHistory) main.pushNavigationHistory(true, new NavigationHistoryEntry(folder, false, null));
        } else {
            main.currentPane2Files = files;
            main.pane2Folder = folder;
            if (addToHistory) main.pushNavigationHistory(false, new NavigationHistoryEntry(folder, false, null));
        }
        if (pane1 == (main.lastPaneSelected == 1)) main.paneStateOps.setCurrentFolder(folder, files);
        RecyclerView pane = main.paneView(pane1);
        File parent = SafFs.parentOf(folder);
        // Without a parent the ".." row points at the folder itself, which
        // goUp recognizes as a no-op.
        pane.setAdapter(new MainFilesArrayAdapter(main, files, parent != null ? parent : folder, pane1, false, null));
        main.updatePaneEmptyState(pane1, files.length == 0);
        main.playPaneTransition(pane, pane1);
        if ((pane1 ? main.lastPaneSelected == 1 : main.lastPaneSelected == 2)) main.multiSelect.setMultiSelectModeUI(false);
        main.markInitialPaneLoaded(pane1);
        main.updateNavigationButtons();
    }
    void loadRemoteFolder(RemoteFile folder, boolean pane1, boolean addToHistory) {
        ArchiveExitGuardOps.guardPaneArchiveExit(main, pane1, null, () -> loadRemoteFolderUnchecked(folder, pane1, addToHistory));
    }

    void loadRemoteFolderUnchecked(RemoteFile folder, boolean pane1, boolean addToHistory) {
        final long gen = pane1 ? main.paneLoadGen1 : main.paneLoadGen2;
        main.saveCurrentPaneScroll(pane1);
        final int[] saved = main.paneStateOps.getSavedScrollForLocation(pane1, "file:" + folder.getAbsolutePath());
        main.listingExecutor.execute(() -> {
            try {
                RemoteFile listedFolder = folder;
                List<RemoteEntry> entries;
                try {
                    entries = listedFolder.connection.client.list(listedFolder.entry.path);
                } catch (Exception firstFailure) {
                    if (!(listedFolder.connection.client instanceof SmbClient)
                            || !NetworkController.isClosedSmbShareFailure(firstFailure)) throw firstFailure;
                    listedFolder = main.network.reconnectClosedSmbShare(listedFolder);
                    entries = listedFolder.connection.client.list(listedFolder.entry.path);
                }
                final RemoteFile connectedFolder = listedFolder;
                RemoteFile[] files = entries.stream().map(e -> new RemoteFile(connectedFolder.connection, e))
                        .filter(main.paneStateOps::isNotHidden).toArray(RemoteFile[]::new);
                main.sortFilter.sortFiles(files, connectedFolder.displayPath());
                main.handler.post(() -> {
                    if (main.isFinishing() || main.isDestroyed() || gen != (pane1 ? main.paneLoadGen1 : main.paneLoadGen2)) return;
                    if (pane1) { main.pane1Folder = connectedFolder; main.currentPane1Files = files; }
                    else { main.pane2Folder = connectedFolder; main.currentPane2Files = files; }
                    main.setPaneBuildType(pane1, null);
                    if (addToHistory) main.pushNavigationHistory(pane1, new NavigationHistoryEntry(connectedFolder, false, null));
                    RecyclerView pane = main.paneView(pane1);
                    pane.setAdapter(new RemoteFilesArrayAdapter(main, connectedFolder, files, pane1));
                    main.updatePaneEmptyState(pane1, files.length == 0);
                    main.network.refreshSpace(connectedFolder.connection);
                    main.playPaneTransition(pane, pane1);
                    if (pane1 == (main.lastPaneSelected == 1)) {
                        main.multiSelect.setMultiSelectModeUI(false);
                        main.paneStateOps.setCurrentPane(main.lastPaneSelected);
                    }
                    main.markInitialPaneLoaded(pane1);
                    main.updateNavigationButtons();
                    if (saved != null) main.restorePaneScroll(pane1, saved);
                });
            } catch (Exception e) {
                main.handler.post(() -> {
                    if (!main.isDestroyed() && gen == (pane1 ? main.paneLoadGen1 : main.paneLoadGen2)) new ErrorUtil(main).showError(e);
                });
            }
        });
    }

    public long beginNetworkPaneLoad(boolean pane1) {
        main.saveCurrentPaneScroll(pane1);
        invalidatePaneLoad(pane1);
        return pane1 ? main.paneLoadGen1 : main.paneLoadGen2;
    }

    public boolean isNetworkPaneLoadCurrent(boolean pane1, long generation) {
        return !main.isFinishing() && !main.isDestroyed() && generation == (pane1 ? main.paneLoadGen1 : main.paneLoadGen2);
    }

    public void bindFtpFolder(FTPFileWrapper folder, FTPFileWrapper[] files, boolean pane1, boolean addToHistory) {
        main.setPaneBuildType(pane1, null);
        if (pane1) { main.pane1Folder = folder; main.currentPane1Files = files; }
        else { main.pane2Folder = folder; main.currentPane2Files = files; }
        if (addToHistory) main.pushNavigationHistory(pane1, new NavigationHistoryEntry(folder, false, null));
        FTPFileWrapper[] rows = new FTPFileWrapper[files.length + 1];
        rows[0] = new FTPFileWrapper(folder.remotePath(), new EZFtpFile("..",
                folder.remotePath(), EZFtpFile.TYPE_DIRECTORY, 0, null), folder.client, folder.connectionAddress());
        System.arraycopy(files, 0, rows, 1, files.length);
        RecyclerView pane = main.paneView(pane1);
        pane.setAdapter(new FtpFilesArrayAdapter(main, rows, pane1, folder.client));
        main.updatePaneEmptyState(pane1, files.length == 0);
        main.playPaneTransition(pane, pane1);
        if (pane1 == (main.lastPaneSelected == 1)) { main.multiSelect.setMultiSelectModeUI(false); main.paneStateOps.setCurrentFolder(folder, files); }
        main.markInitialPaneLoaded(pane1);
        main.updateNavigationButtons();
    }
    void bindListedFolder(File folder, File[] files, boolean pane1, boolean addToHistory) {
        main.clearArchivePasswordNotice(pane1);
        // Callers pass an array already ordered by sortFiles (folders first, user sort mode).
        try {
            UiPortsPrefs.appSettingsPrefs()
                    .putString(pane1 ? "last_path_1" : "last_path_2", folder.getAbsolutePath());
        } catch (Exception ignored) {
        }

        // Build and attach the replacement before publishing its path. If
        // adapter creation fails, the old listing and its path stay together.
        RecyclerView pane = main.paneView(pane1);
        File parent = BootInspectManager.getParentOrImageOrigin(folder);
        if (parent == null || parent.equals(folder.getParentFile())) {
            File imgParent = SystemImageMountManager.getParentOrImageOrigin(folder);
            if (imgParent != null) parent = imgParent;
        }
        if (parent == null) parent = folder;
        MainFilesArrayAdapter adapter = new MainFilesArrayAdapter(main, files, parent, pane1, false, null);
        pane.setAdapter(adapter);
        main.updatePaneEmptyState(pane1, files.length == 0);

        if (pane1) {
            main.currentPane1Files = files;
            main.pane1Folder = folder;
            if (addToHistory) {
                main.pushNavigationHistory(true, new NavigationHistoryEntry(folder, false, null));
            }
        } else {
            main.currentPane2Files = files;
            main.pane2Folder = folder;
            if (addToHistory) {
                main.pushNavigationHistory(false, new NavigationHistoryEntry(folder, false, null));
            }
        }
        if (pane1 == (main.lastPaneSelected == 1)) main.paneStateOps.setCurrentFolder(folder, files);
        try {
            UiStorePort.Store settings = UiPortsPrefs.uiStore()
                            .open(main.getPackageName() + "_preferences");
            String prefKey = pane1 ? "pane1_selected" : "pane2_selected";
            Set<String> savedSelection = settings.getStringSet(prefKey, null);
            if (savedSelection != null && !savedSelection.isEmpty()) {
                Set<Integer> positions = new HashSet<>();
                for (String s : savedSelection) {
                    try {
                        positions.add(Integer.parseInt(s));
                    } catch (Exception ignored) {}
                }
                adapter.restoreSelection(positions);
                settings.edit().remove(prefKey).apply();
            }
        } catch (Exception ignored) {}
        
        main.playPaneTransition(pane, pane1);
        if ((pane1 ? main.lastPaneSelected == 1 : main.lastPaneSelected == 2)) main.multiSelect.setMultiSelectModeUI(false);
        main.markInitialPaneLoaded(pane1);
        main.updateNavigationButtons();
    }
    public void loadFolderInPane(File folder, boolean pane1) {
        loadFolderInPane(folder, pane1, true);
    }

    /** Bumps the generation so any in-flight async load for this pane is dropped on arrival. */
    void invalidatePaneLoad(boolean pane1) {
        if (pane1) main.paneLoadGen1++;
        else main.paneLoadGen2++;
    }

    void cancelPaneIconLoader(boolean pane1) {
        RecyclerView rv = main.paneView(pane1);
        if (rv != null && rv.getAdapter() instanceof MainFilesArrayAdapter adapter) {
            adapter.cancelIconLoader();
        }
    }

    /**
     * Cold-start / non-interactive plain-folder load: listing, filtering and
     * sorting run on {@link #main.listingExecutor}; only the adapter bind runs on
     * the main thread. FTP and archive folders fall back to the synchronous
     * path. A generation guard keeps a slow listing from overwriting a newer
     * pane (e.g. the user navigated before it finished).
     */
    public void loadFolderInPaneAsync(File folder, boolean pane1, boolean addToHistory) {
        loadFolderInPaneAsync(folder, pane1, addToHistory, null);
    }

    public void loadFolderInPaneAsync(File folder, boolean pane1) {
        loadFolderInPaneAsync(folder, pane1, true);
    }

    /**
     * @param afterBind optional main-thread hook running right after the new
     *                  adapter is bound (e.g. scroll restore). Null to skip.
     */
    public void loadFolderInPaneAsync(File folder, boolean pane1, boolean addToHistory, Runnable afterBind) {
        File destZip = (folder != null
                && !(folder instanceof RemoteFile)
                && !(folder instanceof FTPFileWrapper)
                && !SafFs.isSaf(folder)
                && ArchiveUtil.isSupportedArchive(folder.getName())
                && !folder.isDirectory()) ? folder : null;
        ArchiveExitGuardOps.guardPaneArchiveExit(main, pane1, destZip,
                () -> loadFolderInPaneAsyncUnchecked(folder, pane1, addToHistory, afterBind));
    }

    void loadFolderInPaneAsyncUnchecked(File folder, boolean pane1, boolean addToHistory, Runnable afterBind) {
        if (folder instanceof RemoteFile || folder instanceof FTPFileWrapper || SafFs.isSaf(folder)
                || (ArchiveUtil.isSupportedArchive(folder.getName()) && !folder.isDirectory())) {
            loadFolderInPaneUnchecked(folder, pane1, addToHistory);
            if (afterBind != null) {
                try {
                    afterBind.run();
                } catch (Exception ignored) {
                }
            }
            return;
        }
        invalidatePaneLoad(pane1);
        cancelPaneIconLoader(pane1);
        final long gen = pane1 ? main.paneLoadGen1 : main.paneLoadGen2;
        final String folderPath = folder.getAbsolutePath();
        main.saveCurrentPaneScroll(pane1);
        String targetKey = folder == null ? null : "file:" + folder.getAbsolutePath();
        final int[] saved = main.samePlainFolderShown(folder, pane1) ? main.capturePaneScroll(pane1) : main.paneStateOps.getSavedScrollForLocation(pane1, targetKey);
        if (!main.samePlainFolderShown(folder, pane1)) {
            main.clearGreen(pane1);
            if (!pane1) main.locateDiffOps.clearDiffColors();
        }
        main.listingExecutor.execute(() -> {
            final File[] files;
            try {
                files = main.listPlainFolder(folder, pane1, gen);
            } catch (Exception e) {
                main.handler.post(() -> {
                    if (!main.isFinishing() && !main.isDestroyed() && gen == (pane1 ? main.paneLoadGen1 : main.paneLoadGen2))
                        new ErrorUtil(main).showError(e);
                });
                return;
            }
            if (files == null || gen != (pane1 ? main.paneLoadGen1 : main.paneLoadGen2)) return;
            try {
                main.sortFilter.sortFiles(files, folderPath);
            } catch (Exception ignored) {
            }
            if (gen != (pane1 ? main.paneLoadGen1 : main.paneLoadGen2)) return;
            final String detectedBuildType = BuildSaveFabOps.isPlainLocalBuildFolder(folder)
                    ? ApkBuildTypeDetector.detectDecompiledApkBuildType(files) : null;
            if (gen == (pane1 ? main.paneLoadGen1 : main.paneLoadGen2)) {
                main.setPaneBuildType(pane1, detectedBuildType);
            }
            main.handler.post(() -> {
                try {
                    if (main.isFinishing() || main.isDestroyed()) return;
                    if (gen != (pane1 ? main.paneLoadGen1 : main.paneLoadGen2)) return;
                    main.setPaneBuildType(pane1, detectedBuildType);
                    bindListedFolder(folder, files, pane1, addToHistory);
                } catch (Exception e) {
                    new ErrorUtil(main).showError(e);
                    return;
                }
                if (saved != null) main.restorePaneScroll(pane1, saved);
                if (afterBind != null) {
                    try {
                        afterBind.run();
                    } catch (Exception ignored) {
                    }
                }
            });
        });
    }
}
