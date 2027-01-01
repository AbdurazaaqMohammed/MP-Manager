package io.github.abdurazaaqmohammed.ui.main;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;

import java.io.File;

/** Leave-archive flow moved byte-identical from MainActivity. */
public final class LeaveArchiveOps {

    private LeaveArchiveOps() {
    }

    static boolean isStagedArchive(MainActivity main, File f) {
    if (f == null) return false;
    try {
        String p = f.getCanonicalPath();
        String cache = main.getCacheDir().getCanonicalPath();
        if (p.equals(cache) || p.startsWith(cache + File.separator)) return true;
        String codeCache = main.getCodeCacheDir().getCanonicalPath();
        if (p.equals(codeCache) || p.startsWith(codeCache + File.separator)) return true;
    } catch (Exception ignored) {
    }
    return false;
    }

    public static void leaveArchive(MainActivity main, File zipFile, boolean pane1) {
    leaveArchive(main, zipFile, pane1, null);
    }

    /**
     * Steps out of an archive that is currently open at its root. Nested archives
     * return directly to the parent archive's exact subfolder recorded in
     * {@link ArchiveParent}; other staged archives fall back to pane history,
     * and plain archives return to their containing directory.
     */
    public static void leaveArchive(MainActivity main, File zipFile, boolean pane1, @Nullable String blinkName) {
    if (zipFile == null) return;
    ArchiveParent parent = main.archiveParentOf(zipFile.getAbsolutePath());
    File destArchive = (parent != null && parent.outerZip() != null && parent.outerZip().exists())
            ? parent.outerZip() : null;
    ArchiveExitGuardOps.guardPaneArchiveExit(main, pane1, destArchive, () -> leaveArchiveUnchecked(main, zipFile, pane1, blinkName));
    }

    static void leaveArchiveUnchecked(MainActivity main, File zipFile, boolean pane1, @Nullable String blinkName) {
    if (zipFile == null) return;
    ArchiveParent parent = main.archiveParentOf(zipFile.getAbsolutePath());
    if (parent != null && parent.outerZip() != null && parent.outerZip().exists()) {
        String parentDir = parent.parentDir();
        String entryName = parent.entryName();
        String highlight = (blinkName != null && !blinkName.isEmpty())
                ? (!entryName.isEmpty() ? entryName : blinkName)
                : null;
        boolean synced = main.navigation.syncBackToArchive(pane1, zipFile, parent.outerZip(), parentDir);
        main.loadZipFolderInPaneUnchecked(parent.outerZip(), parentDir, pane1, !synced,
                highlight != null ? () -> main.locateDiffOps.focusAndBlinkItem(pane1, highlight) : null);
        return;
    }
    if (isStagedArchive(main, zipFile) && main.navigation.navigateBack(pane1)) return;
    File outer = zipFile.getParentFile();
    if (outer != null) {
        final String targetBlink = (blinkName != null && !blinkName.isEmpty()) ? blinkName : null;
        main.loadFolderInPaneAsyncUnchecked( outer, pane1, true, targetBlink != null ? () -> main.locateDiffOps.focusAndBlinkItem(pane1, targetBlink) : null);
    }
    }
}
