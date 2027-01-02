package io.github.abdu.ui.files;

import io.github.abdu.privilege.internal.RootFile;
import io.github.abdu.privilege.internal.ShizukuFile;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.util.io.SafFile;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.ui.common.util.Haptics;

import android.os.Build;

import java.io.File;
import java.nio.file.Files;
import java.util.Set;

// MainFilesArrayAdapter row type inspection and click routing. Bodies move verbatim from MainFilesArrayAdapter.
public final class MainFilesAdapterRowOps {
    private MainFilesAdapterRowOps() {}

    /** Entries currently shown (including the up-dir at index 0), for callers that must not re-list. */
    public static File[] getShownFiles(MainFilesArrayAdapter host) {
        if (!(host.values instanceof File[])) return null;
        return (File[]) host.values;
    }

    /**
     * Directory test that also works for root-only paths. A plain
     * {@link File} wrapping e.g. {@code /data/data/...} reports neither
     * directory nor file (the app uid cannot stat it), which previously made
     * the ".." entry fall into the open-as-file branch and fail in
     * {@code PrivilegeManager.Root.streamFromRoot}. Ask the elevated backend instead.
     */
    public static boolean isDir(MainFilesArrayAdapter host, File f) {
        if (f instanceof RootFile rf) return rf.isDirectory();
        try {
            return f != null && f.isDirectory();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Symlink detection for the row badge. Shizuku listings carry the flag
     * from ls; plain listings compare the canonical path (java File follows
     * links for isDirectory/isFile, so this is display-only there).
     */
    public static boolean isSymlink(File f) {
        if (f == null) return false;
        if (f instanceof ShizukuFile sf) return sf.isLink();
        if (f instanceof RootFile rf) return rf.isLink();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                return Files.isSymbolicLink(f.toPath());
            }
            File parent = f.getParentFile();
            String parentCanonical = parent != null ? parent.getCanonicalPath() : "";
            File inCanonicalParent = new File(parentCanonical, f.getName());
            return !inCanonicalParent.getCanonicalPath().equals(inCanonicalParent.getAbsolutePath());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Last resort for a path the app cannot stat (RootFile/ShizukuFile carry the
     * type from their listing, so this is rarely needed). Only the active
     * backend is consulted, and only when the row is actually opened - doing it
     * during bind spawned a shell per row on listings the app cannot stat.
     */
    public static boolean resolveDirViaBackend(MainFilesArrayAdapter host, File f) {
        if (f == null) return false;
        // Provider documents carry their real type; a shell stat on their
        // synthetic path would answer for a file that does not exist.
        if (f instanceof SafFile) return f.isDirectory();
        try {
            String path = f.getAbsolutePath();
            PrivilegeManager.Backend backend = PrivilegeManager.Files.fileBackend(host.context);
            if (backend == PrivilegeManager.Backend.ROOT) {
                return PrivilegeManager.Files.isDirectory(host.context, path);
            }
            if (backend == PrivilegeManager.Backend.SHIZUKU) {
                return PrivilegeManager.Shizuku.isDirectory(host.context, path);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * Opens a row: navigate when it is a folder, open it otherwise. Restricted
     * paths are classified off the UI thread so a tap never blocks on a shell.
     */
    public static void handleRowClick(MainFilesArrayAdapter host, final File f, final String fileName) {
        if (f == null) return;
        if (isDirCached(host, f)) {
            Haptics.perform(host.context.getWindow().getDecorView(), Haptics.Event.NAVIGATION);
            host.context.clearGreen(host.pane1);
            host.context.setSelectedPane(host.pane1 ? 1 : 2);
            host.context.loadFolderInPaneAsync(f, host.pane1);
            return;
        }
        if (f.isFile()) {
            host.context.clearGreen(host.pane1);
            host.context.setSelectedPane(host.pane1 ? 1 : 2);
            if (!host.isSearchResultsMode) {
                host.context.setCurrentFolder(f.getParentFile(), MainFilesAdapterNavOps.getOldValues(host));
            }
            host.fileOpener.handleFileClick(f, fileName);
            return;
        }
        String path = f.getAbsolutePath();
        if ("/".equals(path)) {
            host.context.clearGreen(host.pane1);
            host.context.setSelectedPane(host.pane1 ? 1 : 2);
            host.context.loadFolderInPaneAsync(f, host.pane1);
            return;
        }
        if ((f instanceof RootFile rf && rf.hasRootStat())
                || (f instanceof ShizukuFile sf && sf.hasStat())) {
            // Listing already resolved directory/file/symlink target status; avoid a second backend fork.
            host.context.clearGreen(host.pane1);
            host.context.setSelectedPane(host.pane1 ? 1 : 2);
            host.context.loadFolderInPaneAsync(f, host.pane1);
            return;
        }
        AppExecutors.io().execute(() -> {
            final boolean dir = resolveDirViaBackend(host, f);
            host.context.handler.post(() -> {
                try {
                    host.context.clearGreen(host.pane1);
                    host.context.setSelectedPane(host.pane1 ? 1 : 2);
                    if (dir) {
                        host.context.loadFolderInPaneAsync(f, host.pane1);
                    } else if (f.isFile() || PrivilegeManager.Files.isFile(host.context, path)) {
                        if (!host.isSearchResultsMode) {
                            host.context.setCurrentFolder(f.getParentFile(), MainFilesAdapterNavOps.getOldValues(host));
                        }
                        host.fileOpener.handleFileClick(f, fileName);
                    } else {
                        // Neither confirmed file nor confirmed dir; retry as folder navigation
                        host.context.loadFolderInPaneAsync(f, host.pane1);
                    }
                } catch (Exception ignored) {
                }
            });
        });
    }

    /** Local directory test, memoized per listing. Never shells out. */
    public static boolean isDirCached(MainFilesArrayAdapter host, File f) {
        if (f == null) return false;
        String key;
        try {
            key = f.getAbsolutePath();
        } catch (Exception ignored) {
            return isDir(host, f);
        }
        Boolean cached = host.dirMemo.get(key);
        if (cached != null) return cached;
        boolean result = isDir(host, f);
        try {
            host.dirMemo.put(key, result);
        } catch (Exception ignored) {
        }
        return result;
    }

    public static void openWithForFile(MainFilesArrayAdapter host, File file, String fileName) {
        host.fileOpener.openWithForFile(file, fileName);
    }

    /** Zip-aware variant so editors launched from an archive know the entry's source. */
    public static void openWithForFile(MainFilesArrayAdapter host, File file, String fileName, File zipFile, String zipEntryPath) {
        host.fileOpener.openWithForFile(file, fileName, zipFile, zipEntryPath);
    }

    /** True when the menu targets provider documents (single row or any selected row). */
    public static boolean isSafTarget(MainFilesArrayAdapter host, boolean multi, File file, Set<Integer> selection) {
        if (file instanceof SafFile) return true;
        if (!multi) return false;
        for (int bp : selection) {
            if (bp > 0 && bp < host.values.length && host.values[bp] instanceof SafFile) return true;
        }
        return false;
    }
}
