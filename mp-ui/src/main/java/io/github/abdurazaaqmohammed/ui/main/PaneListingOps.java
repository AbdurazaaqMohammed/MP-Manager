package io.github.abdurazaaqmohammed.ui.main;

import android.os.Environment;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.main.ElevatedListingPolicy;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Pane listing engine moved byte-identical from MainActivity. */
final class PaneListingOps {

    private PaneListingOps() {
    }

    /** True when the pane currently lists this exact plain folder. */
    static boolean samePlainFolderShown(MainActivity main, File folder, boolean pane1) {
    try {
        RecyclerView pane = main.paneView(pane1);
        if (pane == null || !(pane.getAdapter() instanceof MainFilesArrayAdapter a) || a.isInZip) return false;
        File shown = main.paneFolder(pane1);
        return shown != null && folder != null
                && shown.getAbsolutePath().equals(folder.getAbsolutePath());
    } catch (Exception e) {
        return false;
    }
    }

    /**
     * Background-safe first half of a plain-folder load: storage listing plus
     * the elevated-backend fallbacks. Any dialog/toast is re-posted to the UI
     * thread so this may run on {@link #listingExecutor}.
     *
     * @return the unsorted listing, or null when the folder cannot be listed
     *         (the user has already been notified in that case).
     */
    static File[] filterNotHidden(MainActivity main, File[] raw) {
    if (raw == null || main.pendingDeletes.isEmpty()) return main.sortFilter.filterNotHidden(raw);
    List<File> kept = new ArrayList<>(raw.length);
    for (File f : raw) {
        if (!main.isPendingDelete(f)) kept.add(f);
    }
    return main.sortFilter.filterNotHidden(kept.toArray(new File[0]));
    }

    static boolean folderStillExists(MainActivity main, File f) {
    if (f == null || main.isPendingDeleteOrDescendant(f)) return false;
    return f.exists() || (PrivilegeManager.Files.fileOpsOn(main)
            && PrivilegeManager.Files.exists(main, f.getAbsolutePath()));
    }

    static File findNearestExistingParent(MainActivity main, File start) {
    File fallback = start;
    while (fallback != null && !folderStillExists(main, fallback)) {
        fallback = fallback.getParentFile();
    }
    if (fallback == null || !folderStillExists(main, fallback)) {
        fallback = Environment.getExternalStorageDirectory();
    }
    return (fallback != null && folderStillExists(main, fallback)) ? fallback : null;
    }

    static File[] listPlainFolder(MainActivity main, File folder, boolean pane1, long generation) {
    if (folder == null) return null;
    if (!main.pendingDeletes.isEmpty() && main.isPendingDeleteOrDescendant(folder)) {
        File validFallback = findNearestExistingParent(main, folder.getParentFile());
        if (validFallback != null && !validFallback.equals(folder)) {
            AppExecutors.runOnUiIfAlive(main, () -> {
                if (main.paneLoadOps.isNetworkPaneLoadCurrent(pane1, generation)) main.loadFolderInPaneAsync(validFallback, pane1, false);
            });
            return null;
        }
    }
    String folderPath = folder.getAbsolutePath();
    boolean restrictedAppData = PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(folderPath);
    boolean nonLocalPath = !main.isDirectLocalPath(folder, folderPath);
    boolean rootListingPath = "/".equals(folderPath)
            || PathGuards.isRootOnlyPath(folderPath)
            || restrictedAppData
            || nonLocalPath;
    PrivilegeManager.Backend fileEngine = PrivilegeManager.Files.fileBackend(main);
    boolean rootAvailable = false;
    if (fileEngine == PrivilegeManager.Backend.ROOT && (rootListingPath || !folder.canRead())) {
        try {
            rootAvailable = PrivilegeManager.Root.isRootAvailable(main);
        } catch (Exception ignored) {
        }
    }
    // 1. Root (mpio serve) is used only when active backend is ROOT and root is available.
    File[] files = null;
    if (rootAvailable && (rootListingPath || !folder.canRead())) {
        files = filterNotHidden(main, PrivilegeManager.Root.listRootFilesWithStat(main, folderPath));
        if (files != null) {
            if (files.length == 0 && !restrictedAppData && main.isDirectLocalPath(folder, folderPath)) {
                File[] local = new File(folderPath).listFiles(main.paneStateOps::isNotHidden);
                if (local != null && local.length > 0) return local;
            }
            return files;
        }
    }

    // 2. Use Shizuku only when its file engine is selected.
    boolean shizukuTried = false;
    boolean shizukuEligible = fileEngine == PrivilegeManager.Backend.SHIZUKU
            && (restrictedAppData || nonLocalPath || !folder.canRead());
    if (shizukuEligible) {
        shizukuTried = true;
        File[] viaShizuku = (folder instanceof io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile)
                ? folder.listFiles()
                : PrivilegeManager.Shizuku.tryList(main, folder);
        if (viaShizuku != null) return filterNotHidden(main, viaShizuku);
    }

    // 3. Direct app-uid filesystem listing (normal user storage, app-private, readable mounts).
    if (!restrictedAppData && !(folder instanceof io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile)) {
        files = folder.listFiles(main.paneStateOps::isNotHidden);
    }

    // 4. Fallback to Shizuku if app-uid listing returned empty/null on an unreadable path and its file engine is selected.
    if (ElevatedListingPolicy.defaultInstance.decide(files == null ? -1 : files.length, EntryCreateOps.canWriteNormally(folder), fileEngine == PrivilegeManager.Backend.SHIZUKU && !shizukuTried) == ElevatedListingPolicy.Decision.RETRY_ELEVATED) {
        File[] viaShizuku = (folder instanceof io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile)
                ? folder.listFiles()
                : PrivilegeManager.Shizuku.tryList(main, folder);
        if (viaShizuku != null && (viaShizuku.length > 0 || files == null)) {
            files = filterNotHidden(main, viaShizuku);
        }
    }
    // Last-resort app listing on restricted path when neither Root nor Shizuku succeeded
    // (e.g. own app package directory inside Android/data without elevated privileges).
    if (files == null && restrictedAppData) {
        files = folder.listFiles(main.paneStateOps::isNotHidden);
    }

    if (!ElevatedListingPolicy.defaultInstance.isListingComplete(files == null ? -1 : files.length, EntryCreateOps.canWriteNormally(folder))) {
        if (fileEngine == PrivilegeManager.Backend.SHIZUKU && restrictedAppData && !PrivilegeManager.Shizuku.ready()) {
            AppExecutors.runOnUiIfAlive(main, () -> {
                try {
                    if (main.paneLoadOps.isNetworkPaneLoadCurrent(pane1, generation)) main.showShizukuGuideOnce(folder, pane1);
                } catch (Exception ignored) {
                }
            });
        }
        if (files == null) {
            if (!folderStillExists(main, folder)) {
                File validFallback = findNearestExistingParent(main, folder.getParentFile());
                if (validFallback != null && !validFallback.equals(folder)) {
                    AppExecutors.runOnUiIfAlive(main, () -> {
                        if (main.paneLoadOps.isNetworkPaneLoadCurrent(pane1, generation)) main.loadFolderInPaneAsync(validFallback, pane1, false);
                    });
                    return null;
                }
            }
            final boolean shizukuOnlyRootPath = rootListingPath
                    && PrivilegeManager.Files.fileBackend(main) == PrivilegeManager.Backend.SHIZUKU;
            AppExecutors.runOnUiIfAlive(main, () -> {
                try {
                    if (main.paneLoadOps.isNetworkPaneLoadCurrent(pane1, generation)) {
                        MpFeedback.show(main, shizukuOnlyRootPath
                                ? main.getString(R.string.shizuku_root_data_unavailable)
                                : main.getString(R.string.open_folder_failed, folder.getName()),
                                main.findViewById(R.id.bottomBar));
                    }
                } catch (Exception ignored) {
                }
            });
            return null;
        }
    }
    return files;
    }
}
