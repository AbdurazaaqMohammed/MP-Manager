package io.github.abdurazaaqmohammed.ui.main;

import android.os.Looper;

import androidx.annotation.Nullable;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.domain.main.ArchiveSaveRules;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

import java.io.File;
import java.util.List;

/**
 * W-13 pass 2 (R30): archive exit guard, unsaved-archive dialogs and dirty
 * pane persistence extracted from MainActivity. Bodies byte-identical;
 * instance access via {@code main}.
 */
public final class ArchiveExitGuardOps {
    private ArchiveExitGuardOps() {
    }

    /**
     * Reloads whichever pane(s) are currently browsing {@code zipFile} (preserving subdir & scroll),
     * bypassing the unsaved-exit guard, and refreshes both Save FABs.
     */
    public static void refreshPanesViewingArchive(MainActivity main, @Nullable File zipFile) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.handler.post(() -> ArchiveExitGuardOps.refreshPanesViewingArchive(main, zipFile));
            return;
        }
        if (zipFile != null) {
            runBypassingExitGuard(main, () -> {
                for (int i = 0; i < 2; i++) {
                    boolean p1 = (i == 0);
                    MainFilesArrayAdapter adapter = main.paneFilesAdapter(p1);
                    File cur = p1 ? main.pane1Folder : main.pane2Folder;
                    if (adapter != null && adapter.isInZip && FileUtils.sameFile(cur, zipFile)) {
                        String inner = adapter.currentZipPath == null ? "" : adapter.currentZipPath;
                        main.loadZipFolderInPaneUnchecked(zipFile, inner, p1, false, null);
                    }
                }
            });
        }
        main.updateArchiveSaveButtons();
    }

    static void runBypassingExitGuard(MainActivity main, Runnable action) {
        boolean prev = main.bypassArchiveExitGuard;
        main.bypassArchiveExitGuard = true;
        try {
            action.run();
        } finally {
            main.bypassArchiveExitGuard = prev;
        }
    }

    private static boolean isNestedDescendantOf(MainActivity main, @Nullable File candidate, @Nullable File ancestor) {
        File cur = candidate;
        for (int i = 0; i < 6 && cur != null; i++) {
            ArchiveParent p = main.archiveParentOf(cur.getAbsolutePath());
            if (p == null || p.outerZip() == null) return false;
            if (FileUtils.sameFile(p.outerZip(), ancestor)) return true;
            cur = p.outerZip();
        }
        return false;
    }

    @Nullable
    private static File dirtyArchiveIfLeaving(MainActivity main, boolean pane1, @Nullable File destArchiveOrNull) {
        MainFilesArrayAdapter adapter = main.paneFilesAdapter(pane1);
        if (adapter == null || !adapter.isInZip) return null;
        File currentZip = main.paneFolder(pane1);
        MainFilesArrayAdapter otherAdapter = main.paneFilesAdapter(!pane1);
        File otherZip = main.paneFolder(!pane1);
        boolean otherInZip = otherAdapter != null && otherAdapter.isInZip;

        if (ArchiveStagingStore.hasPendingChanges(currentZip)) {
            if (destArchiveOrNull != null
                    && (FileUtils.sameFile(currentZip, destArchiveOrNull)
                    || isNestedDescendantOf(main, destArchiveOrNull, currentZip))) {
                return null;
            }
            if (otherInZip && FileUtils.sameFile(otherZip, currentZip)) {
                return null;
            }
            return currentZip;
        }

        File cur = currentZip;
        for (int i = 0; i < 6 && cur != null; i++) {
            ArchiveParent p = main.archiveParentOf(cur.getAbsolutePath());
            if (p == null || p.outerZip() == null) break;
            File outer = p.outerZip();
            if (ArchiveStagingStore.hasPendingChanges(outer)) {
                if (destArchiveOrNull != null
                        && (FileUtils.sameFile(outer, destArchiveOrNull)
                        || isNestedDescendantOf(main, destArchiveOrNull, outer))) {
                    return null;
                }
                if (otherInZip && (FileUtils.sameFile(otherZip, outer) || isNestedDescendantOf(main, otherZip, outer))) {
                    return null;
                }
                return outer;
            }
            cur = outer;
        }
        return null;
    }

    public static void guardPaneArchiveExit(MainActivity main, boolean pane1, @Nullable File destArchiveOrNull, Runnable proceed) {
        if (main.bypassArchiveExitGuard) {
            proceed.run();
            return;
        }
        File dirtyZip = dirtyArchiveIfLeaving(main, pane1, destArchiveOrNull);
        if (dirtyZip == null) {
            proceed.run();
            return;
        }
        showUnsavedArchiveDialog(main, dirtyZip, pane1, () -> guardPaneArchiveExit(main, pane1, destArchiveOrNull, proceed));
    }

    private static void showUnsavedArchiveDialog(MainActivity main, File dirtyZip, boolean pane1, Runnable proceed) {
        int count = ArchiveStagingStore.pendingCount(dirtyZip);
        if (count <= 0) {
            main.updateArchiveSaveButtons();
            proceed.run();
            return;
        }
        AlertDialog dialog = main.dialogUtil.getDialogBuilder()
                .setTitle(R.string.archive_unsaved_title)
                .setMessage(main.getString(R.string.archive_unsaved_message, dirtyZip.getName(), count))
                .setPositiveButton(R.string.archive_exit_save, (d, w) ->
                        main.apkResults.commitStagedArchive(dirtyZip, pane1, proceed))
                .setNeutralButton(R.string.archive_exit_ignore, (d, w) -> {
                    ArchiveStagingStore.discard(dirtyZip);
                    main.updateArchiveSaveButtons();
                    MpFeedback.show(main, main.getString(R.string.archive_changes_discarded), main.findViewById(R.id.bottomBar));
                    proceed.run();
                })
                .setNegativeButton(R.string.archive_exit_stay, null)
                .create();
        dialog.setCancelable(true);
        main.dialogUtil.styleAlertDialog(dialog);
    }

    static void guardAppExit(MainActivity main, Runnable proceedExit) {
        List<File> dirtyArchives = ArchiveStagingStore.allDirtyArchives();
        if (dirtyArchives.isEmpty()) {
            proceedExit.run();
            return;
        }
        File dirtyZip = dirtyArchives.get(0);
        boolean pane1 = FileUtils.sameFile(main.pane1Folder, dirtyZip)
                || (!FileUtils.sameFile(main.pane2Folder, dirtyZip) && main.lastPaneSelected == 1);
        showUnsavedArchiveDialog(main, dirtyZip, pane1, () -> guardAppExit(main, proceedExit));
    }

    static void persistDirtyPaneState(MainActivity main) {
        if (!main.initialPane1Loaded || !main.initialPane2Loaded) return;
        if (ArchiveSaveRules.defaultInstance.shouldSkipPrompt(main.uiPrefs().deferredArchiveSave(), ArchiveStagingStore.hasAnyDirtySession())) return;
        try {
            MainFilesArrayAdapter a1 = main.paneFilesAdapter(true);
            File p1Zip = (a1 != null && a1.isInZip)
                    ? main.pane1Folder : null;
            String p1Sub = p1Zip != null ? (a1.currentZipPath == null ? "" : a1.currentZipPath) : null;
            MainFilesArrayAdapter a2 = main.paneFilesAdapter(false);
            File p2Zip = (a2 != null && a2.isInZip)
                    ? main.pane2Folder : null;
            String p2Sub = p2Zip != null ? (a2.currentZipPath == null ? "" : a2.currentZipPath) : null;
            File cacheDir = main.getCacheDir();
            int active = main.lastPaneSelected;
            ArchiveStagingStore.scheduleOpenPanes(cacheDir, p1Zip, p1Sub, p2Zip, p2Sub, active);
        } catch (Exception ignored) {
        }
    }
}
