package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.io.ArchiveLocationDisplay;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import android.os.Looper;
import android.view.View;
import androidx.recyclerview.widget.LinearLayoutManager;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import java.util.HashMap;
import java.util.Map;

public final class MainPaneStateOps {
    private final MainActivity main;

    MainPaneStateOps(MainActivity activity) {
        this.main = activity;
    }

    MainFilesArrayAdapter paneFilesAdapter(boolean pane1) {
        RecyclerView pane = main.paneView(pane1);
        if (pane != null && pane.getAdapter() instanceof MainFilesArrayAdapter adapter) return adapter;
        return null;
    }

    /** Enters the same-pane copy/move mode (long-press Copy/Move in the file menu). */
    public void startSamePanePaste(boolean move, List<Object> items, boolean pane1) {
        main.samePanePaste.start(move, items, pane1);
        main.updateBuildButtons();
    }

    /** True when both panes list the same folder and the same location inside an archive. */
    boolean panesShowSameFolder() {
        File first = main.pane1Folder;
        File second = main.pane2Folder;
        if (first == null || !first.equals(second)) return false;
        MainFilesArrayAdapter a = paneFilesAdapter(true);
        MainFilesArrayAdapter b = paneFilesAdapter(false);
        if (a == null || b == null) return false;
        if (a.isInZip != b.isInZip) return false;
        return Objects.equals(a.currentZipPath, b.currentZipPath);
    }

    void refreshAllPanes() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.handler.post(main::refreshAllPanes);
            return;
        }
        // Programmatic refresh (onResume / returning from editors): keep scroll
        // position, but never block the main thread on storage I/O.
        try { main.reloadPaneAsync(true, true); } catch (Exception ignored) { }
        try { main.reloadPaneAsync(false, true); } catch (Exception ignored) { }
    }
    public void setCurrentFolder(File curr, File[] files) {
        final long headerGeneration = main.folderHeaderGeneration.incrementAndGet();
        if (files == null) {
            updateFolderCount(0, 0, curr, headerGeneration);
            return;
        }
        // Count from the already-listed array (root listings carry
        // isDirectory via RootFile). Re-listing with curr.listFiles()
        // returns null on root-only dirs and would show 0 folders.
        // Skip the ".." up-entry: getShownFiles() includes the parent
        // folder at index 0, which is not inside curr. A raw listing
        // from loadFolderInPane never contains curr's parent, so also
        // guard by parent equality instead of blindly skipping index 0.
        File upDir = null;
        try {
            upDir = curr == null ? null : curr.getParentFile();
        } catch (Exception ignored) {
        }
        // At filesystem root there is no parent; the adapter reuses the
        // folder itself as the ".." entry, so skip that too.
        final boolean skipFirst = files.length > 0 && (files[0] != null
                && (files[0].equals(upDir) || (upDir == null && files[0].equals(curr))));
        // One isDirectory() per entry is one stat syscall per entry. Doing that
        // on the main thread blocked the first frame of big listings such as
        // /vendor, so count in the background and post just the two numbers.
        final File folder = curr;
        main.statsExecutor.execute(() -> {
            int foldersCount = 0;
            for (int i = 0; i < files.length; i++) {
                File f = files[i];
                try {
                    if (f == null) continue;
                    if (i == 0 && skipFirst) continue;
                    if (f.isDirectory()) foldersCount++;
                } catch (Exception ignored) {
                }
            }
            int listed = files.length - (skipFirst ? 1 : 0);
            updateFolderCount(foldersCount, listed - foldersCount, folder, headerGeneration);
        });
    }

    void updateFolderCount(int foldersCount, int totalCount, File curr, long headerGeneration) {
        TextView currentFolderPath = main.findViewById(R.id.currentFolderPath);
        final int finalFoldersCount = foldersCount;
        final int finalTotalCount = totalCount;
        final String path = curr == null ? ""
                : (curr instanceof RemoteFile remote ? remote.displayPath()
                : (curr instanceof FTPFileWrapper ftpFolder ? ftpFolder.displayPath()
                : (curr instanceof SafFile ? ((SafFile) curr).getDisplayPath() : curr.getPath())));
        main.handler.post(() -> {
            if (headerGeneration != main.folderHeaderGeneration.get()) return;
            main.uiHelper.applyFolderPath(currentFolderPath, path);
            main.<TextView>findViewById(R.id.folderCount)
                    .setText(main.rss.getString(R.string.folders_files_x, finalFoldersCount, finalTotalCount));
        });
    }

    public void setCurrentPane(int pane) {
        main.lastPaneSelected = pane;
        main.paneHighlight.onPaneSelected(pane, true);
        RecyclerView.Adapter a = main.getCurrentPane().getAdapter();
        boolean b = a instanceof MainFilesArrayAdapter;
        BottomBarLongPressHelper.applyBottomButtonEnabled(main, R.id.syncPaneButton,
                b || a instanceof RemoteFilesArrayAdapter,
                BottomBarButtonId.SYNC);
        if (b) {
            MainFilesArrayAdapter adapter = (MainFilesArrayAdapter) a;
            if (adapter.isInZip) {
                // Show the full archive location (zip!/inner), not just the
                // inner path: currentZipPath is "" at the archive root, which
                // would otherwise blank the header when the pane is selected.
                File zipFile = pane == 1 ? main.pane1Folder : main.pane2Folder;
                String inner = adapter.currentZipPath == null ? "" : adapter.currentZipPath;
                String display = ArchiveLocationDisplay.format(zipFile, inner);
                setCurrentFolder(display, Arrays.asList(adapter.values));
            } else {
                File curr = pane == 1 ? main.pane1Folder : main.pane2Folder;
                // ShizukuFile.listFiles() can't list; reuse the entries the adapter already shows.
                File[] shown = adapter.getShownFiles();
                if (shown == null) shown = main.paneFiles(pane == 1);
                // Never list here: this runs on the UI thread on every tap and
                // ShizukuFile.listFiles() spawns a shell process. The cached
                // pane array is the same data the adapter is already showing.
                setCurrentFolder(curr, shown);
            }
        } else if (a instanceof RemoteFilesArrayAdapter remote) {
            setCurrentFolder(remote.folder, remote.files);
        } else if (a instanceof FtpFilesArrayAdapter) {
            setCurrentFolder(pane == 1 ? main.pane1Folder : main.pane2Folder, main.paneFiles(pane == 1));
        }
        main.updateNavigationButtons();
    }

    public void setSelectedPane(int pane) {
        if (main.lastPaneSelected == pane) return;
        main.lastPaneSelected = pane;
        main.paneHighlight.onPaneSelected(pane, true);
        main.updateNavigationButtons();
    }

    /** Shows an archive location in the pane header in the one canonical form. */
    public void setCurrentArchiveFolder(boolean pane1, String inner, List<?> files) {
        File archive = main.paneFolder(pane1);
        setCurrentFolder(ArchiveLocationDisplay.format(archive, inner), files);
    }

    public void setCurrentFolder(String path, List<?> files) {
        final long headerGeneration = main.folderHeaderGeneration.incrementAndGet();
        AppExecutors.io().execute(() -> {
            int foldersCount = 0;
            for(Object item : files) {
                // Skip the ".." up-entry (fullPath == null): it is not inside
                // this folder and must not inflate the folder count.
                if(item instanceof ZipEntryInfo z) {
                    if (z.getFullPath() == null) continue;
                    if (z.isDirectory()) foldersCount++;
                }
                else if (item instanceof File && ((File) item).isDirectory()) foldersCount++;
            }
            int finalFoldersCount = foldersCount;
            main.handler.post(() -> {
                if (headerGeneration != main.folderHeaderGeneration.get()) return;
                TextView currentFolderPath = main.findViewById(R.id.currentFolderPath);
                main.uiHelper.applyFolderPath(currentFolderPath, path);
                main.<TextView>findViewById(R.id.folderCount).setText(
                        new StringBuilder("Folders: ").append(finalFoldersCount).append(" Files: ")
                                .append(files.size() - finalFoldersCount));
            });
        });
    }

    void setCurrentFolderFromSelected(File curr, Set<File> files) {
        main.folderHeaderGeneration.incrementAndGet();
        TextView currentFolderPath = main.findViewById(R.id.currentFolderPath);
        main.uiHelper.applyFolderPath(currentFolderPath, SafFile.displayPathOf(curr));
        int foldersCount = 0;
        for (File file : files)
            if (file.isDirectory())
                foldersCount++;
        main.<TextView>findViewById(R.id.folderCount).setText(
                new StringBuilder("Folders: ").append(foldersCount).append(" Files: ")
                        .append(files.size() - foldersCount));
    }

    int[] capturePaneScroll(boolean pane1) {
        try {
            RecyclerView pane = main.paneView(pane1);
            if (pane == null || pane.getLayoutManager() == null) return null;
            if (pane.getLayoutManager() instanceof LinearLayoutManager lm) {
                int pos = lm.findFirstVisibleItemPosition();
                if (pos == RecyclerView.NO_POSITION) return null;
                View v = lm.findViewByPosition(pos);
                return new int[]{pos, v == null ? 0 : v.getTop()};
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    void restorePaneScroll(boolean pane1, int[] saved) {
        if (saved == null) return;
        try {
            RecyclerView pane = main.paneView(pane1);
            if (pane == null || !(pane.getLayoutManager() instanceof LinearLayoutManager lm)) return;
            // Restore before the first frame, so the fade starts at the top visible row.
            if (pane instanceof FastScrollerRecyclerView list && list.isRowFadeInRunning()
                    && saved[0] >= 0) {
                lm.scrollToPositionWithOffset(saved[0], saved[1]);
            }
            main.handler.post(() -> {
                try {
                    RecyclerView.Adapter<?> adapter = pane.getAdapter();
                    int count = adapter == null ? 0 : adapter.getItemCount();
                    int pos = count <= 0 ? 0 : Math.max(0, Math.min(saved[0], count - 1));
                    lm.scrollToPositionWithOffset(pos, saved[1]);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    final Map<String, int[]> folderScrollPositions1 = new HashMap<>();
    final Map<String, int[]> folderScrollPositions2 = new HashMap<>();
    int[] getSavedScrollForLocation(boolean pane1, String key) {
        if (key == null) return null;
        try {
            return (pane1 ? folderScrollPositions1 : folderScrollPositions2).get(key);
        } catch (Exception ignored) {
            return null;
        }
    }

    boolean isSameLocationInPanes() {
        if (main.pane1Folder == null || main.pane2Folder == null) return false;
        if (!main.pane1Folder.equals(main.pane2Folder)) return false;
        try {
            RecyclerView p1 = main.findViewById(R.id.listViewPane1);
            RecyclerView p2 = main.findViewById(R.id.listViewPane2);
            if (p1 != null && p2 != null
                    && p1.getAdapter() instanceof MainFilesArrayAdapter a1
                    && p2.getAdapter() instanceof MainFilesArrayAdapter a2) {
                if (a1.isInZip != a2.isInZip) return false;
                if (a1.isInZip) {
                    return Objects.equals(a1.currentZipPath, a2.currentZipPath);
                }
            }
        } catch (Exception ignored) {}
        return true;
    }

    public boolean arePanesInSameFolder() {
        if (main.pane1Folder == null || main.pane2Folder == null) return false;
        if (main.pane1Folder.equals(main.pane2Folder)) return true;
        try {
            return main.pane1Folder.getCanonicalFile().equals(main.pane2Folder.getCanonicalFile());
        } catch (Exception e) {
            return false;
        }
    }

    File unwrapLocalFolder(File folder) {
        if (folder instanceof RootFile
                || folder instanceof io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile) {
            String path = folder.getAbsolutePath();
            if (main.isDirectLocalPath(folder, path)
                    && !PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(path)) {
                return new File(path);
            }
        }
        return folder;
    }

    boolean paneFolderIsEditableArchive(boolean pane1) {
        try {
            File folder = main.paneFolder(pane1);
            return folder != null && folder.isFile() && ArchiveBrowseUtil.isZipLike(folder);
        } catch (Exception e) {
            return false;
        }
    }

    boolean isStagedEditPath(File file) {
        if (file == null) return false;
        if (UiPortsEditor.dexWorkspaceRepository().workspaceFor(file) != null) return true;
        try {
            String path = file.getPath();
            return path.startsWith(main.getCacheDir().getPath()) || path.startsWith(main.getFilesDir().getPath());
        } catch (Exception e) {
            return false;
        }
    }

    boolean isPendingDeleteOrDescendant(File f) {
        if (f == null || main.pendingDeletes.isEmpty()) return false;
        String target = canonicalPendingKey(f.getAbsolutePath());
        for (String pending : main.pendingDeletes) {
            if (pending == null || pending.isEmpty()) continue;
            String p = canonicalPendingKey(pending);
            if (target.equals(p) || target.startsWith("/".equals(p) ? "/" : p + "/")) {
                return true;
            }
        }
        return false;
    }

    void setLogEnabled(boolean logEnabled) {
        main.logEnabled = logEnabled;
        try {
            UiPortsPrefs.appSettingsPrefs()
                    .putBoolean("logEnabled", logEnabled);
        } catch (Exception ignored) {
        }
    }

    void refreshVisibleFileLists() {
        for (int id : new int[]{R.id.listViewPane1, R.id.listViewPane2}) {
            RecyclerView pane = main.findViewById(id);
            if (pane == null) continue;
            RecyclerView.Adapter<?> adapter = pane.getAdapter();
            if (adapter instanceof MainFilesArrayAdapter mfa) {
                mfa.reloadDisplayPrefs();
            } else if (adapter instanceof FtpFilesArrayAdapter ftpAdapter) {
                ftpAdapter.reloadDisplayPrefs();
            } else if (adapter instanceof RemoteFilesArrayAdapter remoteAdapter) {
                remoteAdapter.reloadDisplayPrefs();
            } else if (adapter != null) {
                adapter.notifyDataSetChanged();
            }
        }
    }

    private static String canonicalPendingKey(String path) {
        String p = path;
        if (p.equals("/sdcard") || p.startsWith("/sdcard/")) {
            p = "/storage/emulated/0" + p.substring("/sdcard".length());
        }
        while (p.endsWith("/") && p.length() > 1) p = p.substring(0, p.length() - 1);
        return p;
    }

    public void refreshSidebarAsync(List<String> sectionOrder) {
        try {
            main.sidebar.refreshSidebarAsync(sectionOrder != null ? sectionOrder : main.getSidebarSectionOrder());
        } catch (Exception ignored) {
        }
    }

    void markInitialPaneLoaded(boolean pane1) {
        if (pane1) main.initialPane1Loaded = true;
        else main.initialPane2Loaded = true;
    }

    public boolean isNotHidden(File f) {
        if (main.isPendingDelete(f)) return false;
        return main.sortFilter.isNotHidden(f);
    }

    public boolean isNotHidden(ZipEntryInfo e) {
        return main.sortFilter.isNotHidden(e);
    }

    public void saveCurrentPaneScroll(boolean pane1) {
        try {
            RecyclerView pane = main.paneView(pane1);
            if (pane == null || pane.getAdapter() == null) return;
            RecyclerView.Adapter<?> a = pane.getAdapter();
            String key = null;
            if (a instanceof MainFilesArrayAdapter mfa) {
                if (mfa.isInZip) {
                    File zip = main.paneFolder(pane1);
                    if (zip != null) key = "zip:" + zip.getAbsolutePath() + "!" + (mfa.currentZipPath == null ? "" : mfa.currentZipPath);
                } else {
                    File shown = main.paneFolder(pane1);
                    if (shown != null) key = "file:" + shown.getAbsolutePath();
                }
            }
            if (key != null) {
                int[] scroll = capturePaneScroll(pane1);
                if (scroll != null) {
                    (pane1 ? folderScrollPositions1 : folderScrollPositions2).put(key, scroll);
                }
            }
        } catch (Exception ignored) {
        }
    }
}

