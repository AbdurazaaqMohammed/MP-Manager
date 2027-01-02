package io.github.abdu.ui.main;
// FileIconLoader cancellation, display prefs, permissions and row stats. Bodies move verbatim from FileIconLoader.

import io.github.abdu.app.UiPortsFiles;
import io.github.abdu.domain.files.DirSizeStore;
import io.github.abdu.domain.settings.main.UiPrefsPort;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.privilege.api.ShellSession;
import io.github.abdu.privilege.internal.RootFile;
import io.github.abdu.privilege.internal.ShizukuFile;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.text.FilePermissions;
import io.github.abdu.util.text.FileSize;
import io.github.abdu.util.text.ShellQuote;

import android.graphics.drawable.Drawable;
import android.system.Os;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import java.io.File;

public final class FileIconRowStatsOps {
    /** Folder-size cache through the domain port. */
    public static DirSizeStore store() {
        return UiPortsFiles.dirSizeStore();
    }

    /** Cancels in-flight batch folder size prefetching when navigating away or detaching adapter. */
    public static void cancel(FileIconLoader host) {
        host.cancelled = true;
        host.queriedTreeParents.clear();
        synchronized (host.scrollBatchLock) {
            if (host.scrollBatchFuture != null) {
                host.scrollBatchFuture.cancel(false);
                host.scrollBatchFuture = null;
            }
            host.pendingScrollDirs.clear();
            host.pendingScrollPaths.clear();
        }
        AppExecutors.runOnUiIfAlive(host.context, host.pendingFolderRows::clear);
    }

    public static boolean claimBackendStatSlot(FileIconLoader host, String tag) {
        if (host.backendStatBudget.getAndDecrement() <= 0) {
            // Remember the refusal so rebinding this row does not retry.
            synchronized (host.STATS_LOCK) {
                host.sizeCache.put(tag, -1L);
                host.mtimeCache.put(tag, 0L);
            }
            return false;
        }
        return true;
    }

    public static void syncThemeIcons(FileIconLoader host) {
        FileIconThumbnailOps.ensureCachedIcons(host.context, host.context.theme);
        if (host.loaderThemeVersion != host.iconThemeVersion) {
            host.loaderThemeVersion = host.iconThemeVersion;
            host.iconMemo.clear();
        }
    }

    /** Refreshes display prefs (scale, date format, permissions) after Settings edits. */
    public static void reloadDisplayPrefs(FileIconLoader host) {
        host.dateTextSize = FileIconThumbnailOps.uiPrefs().dateSize(FileIconThumbnailOps.uiPrefs().scale());
        host.dateTextSizePx = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
                host.dateTextSize, host.context.getResources().getDisplayMetrics()));
        host.datePattern = FileIconThumbnailOps.uiPrefs().datePattern();
        boolean nextShowPerms = FileIconThumbnailOps.uiPrefs().showFilePermissions();
        if (nextShowPerms != host.showPerms) {
            host.showPerms = nextShowPerms;
            host.permMemo.clear();
        }
    }

    public static Drawable getCachedApkIcon(FileIconLoader host) {
        return host.cachedApkIcon;
    }

    public static String detailPrefixIfPerms(FileIconLoader host, File file) {
        if (!host.showPerms || file == null) return null;
        try {
            String path = file.getAbsolutePath();
            return FileIconSizeOps.isUserStorage(path) ? null : permOf(host, file, path);
        } catch (Exception e) {
            return null;
        }
    }

    public static void showFileStats(FileIconLoader host, File file, TextView view, long size, long mtime) {
        view.setVisibility(View.VISIBLE);
        applyDateTextSize(host, view);
        view.setText(new StringBuilder(detailPrefix(host, file, mtime))
                .append(' ').append(FileSize.getHumanReadableFileSize(size)));
    }

    /**
     * TextView.setTextSize() re-measures and requests a layout even when the size
     * is unchanged. Called per bound row that made every bind cost a layout pass,
     * which is what made big folders stutter while scrolling.
     */
    public static void applyDateTextSize(FileIconLoader host, TextView view) {
        if (view.getTextSize() != host.dateTextSizePx) view.setTextSize(host.dateTextSize);
    }

    /**
     * Leading detail text for a row: the formatted date, or Unix permissions
     * when the permissions option is on and the path is outside user storage.
     * Unknown permissions fall back to the date until the async lookup replaces
     * them.
     */
    public static String detailPrefix(FileIconLoader host, File file, long mtime) {
        String date = FileIconThumbnailOps.uiPrefs().formatDate(host.datePattern, mtime);
        if (!host.showPerms || file == null) return date;
        String path;
        try {
            path = file.getAbsolutePath();
        } catch (Exception e) {
            return date;
        }
        if (FileIconSizeOps.isUserStorage(path)) return date;
        String perms = permOf(host, file, path);
        return perms != null ? perms : date;
    }

    /**
     * Permission display for a path ("rwxr-x--x (750)"), or null when unknown.
     * Listing-carried metadata first ({@link RootFile} and {@link ShizukuFile} cache
     * either the {@code ls -l} mode column or octal stat output), then a local
     * {@code lstat}, which answers every world-stat-able path such as /system
     * with no shell at all. Misses are not memoized here so the async backend
     * lookup can fill the memo.
     */
    public static String permOf(FileIconLoader host, File file, String path) {
        String memo = host.permMemo.get(path);
        if (memo != null) return memo.isEmpty() ? null : memo;
        String perms = null;
        String mode = null;
        if (file instanceof RootFile) {
            mode = ((RootFile) file).getRootMode();
        } else if (file instanceof ShizukuFile) {
            mode = ((ShizukuFile) file).getMode();
        }
        if (mode != null) {
            perms = FilePermissions.formatLsMode(mode);
            if (perms == null) perms = FilePermissions.formatOctal(mode);
        }
        if (perms != null) {
            int stMode = statModeLocal(path);
            if (stMode >= 0) perms = FilePermissions.formatMode(stMode);
        }
        if (perms != null) host.permMemo.put(path, perms);
        return perms;
    }

    /** Local lstat; -1 when the app uid cannot stat the path. */
    public static int statModeLocal(String path) {
        try {
            return Os.lstat(path).st_mode;
        } catch (Throwable t) {
            return -1;
        }
    }

    public static boolean canElevateStats(FileIconLoader host) {
        return host.elevatedStatsAvailable;
    }

    /**
     * {@code stat -c %a} through the active backend, or null when it cannot
     * answer. The root mirror alone returns "Root mode is disabled" outside
     * root mode, which used to memoize a permanent miss for every row while
     * Shizuku was live; under Shizuku the shared shell session answers.
     */
    public static String backendPermissions(FileIconLoader host, String path) {
        try {
            if (PrivilegeManager.Root.isRootAvailable(host.context)) {
                PrivilegeManager.Root.StatInfo st = PrivilegeManager.Root.statInfo(host.context, path);
                if (st != null && st.exists() && st.mode() != null) {
                    return FilePermissions.formatOctal(st.mode());
                }
                return FilePermissions.formatOctal(
                        PrivilegeManager.Root.getPermissions(host.context, path));
            }
            if (PrivilegeManager.active(host.context) == PrivilegeManager.Backend.SHIZUKU
                    || PrivilegeManager.Shizuku.ready()) {
                ShellSession.Result r = PrivilegeManager.shell().exec(
                        "stat -c %a " + ShellQuote.escapeShellArg(path), 30);
                if (r.success && r.stdout != null) {
                    return FilePermissions.formatOctal(r.stdout.trim());
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Kicks the backend permission lookup for a row whose date is already shown. */
    public static void maybeFetchPerms(FileIconLoader host, File file, TextView view, long size, long mtime) {
        if (!host.showPerms) return;
        String path;
        try {
            path = file.getAbsolutePath();
        } catch (Exception e) {
            return;
        }
        if (FileIconSizeOps.isUserStorage(path) || host.permMemo.get(path) != null) return;
        if (!canElevateStats(host)) {
            host.permMemo.put(path, "");
            return;
        }
        requestBackendPerms(host, file, path, view, size, mtime);
    }

    /**
     * Backend permission lookup for one path, deduped per path like the
     * size/mtime stats and bounded by the same per-listing budget. Resolves
     * perms or "" (failed) into the memo and re-renders the row while it is
     * still bound to this path; folder rows fall back to their date detail
     * instead of staying blank.
     */
    public static void requestBackendPerms(FileIconLoader host, File file, String path, TextView view, long size, long mtime) {
        // Tag the row first: when a lookup for this path is already in flight
        // that one renders it, and a recycled row must not keep a stale tag.
        view.setTag(path);
        synchronized (host.STATS_LOCK) {
            if (!host.pendingStats.add(path)) return;
        }
        if (host.backendStatBudget.getAndDecrement() <= 0) {
            FileIconStatsOps.releasePending(path);
            // Budget spent: remember the miss so rebinding does not retry, and
            // keep the ordinary detail visible.
            host.permMemo.put(path, "");
            if (FileIconSizeOps.treatAsFolder(file)) restoreFolderRow(host, file, view, mtime);
            return;
        }
        host.backendStatService.execute(() -> {
            if (!path.equals(view.getTag())) {
                FileIconStatsOps.releasePending(path);
                return;
            }
            String resolved = backendPermissions(host, path);
            FileIconStatsOps.releasePending(path);
            host.permMemo.put(path, resolved != null ? resolved : "");
            if (!path.equals(view.getTag())) return;
            final String perms = resolved;
            AppExecutors.runOnUiIfAlive(host.context, () -> {
                if (!path.equals(view.getTag())) return;
                if (perms != null) {
                    if (FileIconSizeOps.treatAsFolder(file)) {
                        renderFolderDetail(host, file, view, perms);
                    } else {
                        view.setVisibility(View.VISIBLE);
                        applyDateTextSize(host, view);
                        view.setText(new StringBuilder(perms)
                                .append(' ').append(FileSize.getHumanReadableFileSize(size)));
                    }
                } else if (FileIconSizeOps.treatAsFolder(file)) {
                    restoreFolderRow(host, file, view, mtime);
                }
            });
        });
    }

    /** Date-based folder detail again after permissions turned out unavailable. */
    public static void restoreFolderRow(FileIconLoader host, File file, TextView view, long mtime) {
        FileIconStatsOps.showFolderDate(host, file, view, new long[]{1, 0, mtime});
    }

    /** Folder row detail: permissions text, plus the folder size per its mode. */
    public static void renderFolderDetail(FileIconLoader host, File file, TextView view, String perms) {
        if (FileIconThumbnailOps.uiPrefs().folderSizeMode() == UiPrefsPort.FOLDER_SIZE_NONE) {
            view.setVisibility(View.VISIBLE);
            applyDateTextSize(host, view);
            view.setText(perms);
            return;
        }
        FileIconSizeOps.showFolderSizeAndDate(host, file, view, perms);
    }

    /**
     * isDir/size/mtime for a listing entry, memoized per listing. Every rebind
     * of a plain {@link File} otherwise costs three syscalls, which is what made
     * large system folders such as /vendor stutter while scrolling.
     */
    public static long[] metaOf(FileIconLoader host, File file) {
        String key;
        try {
            key = file.getAbsolutePath();
        } catch (Exception e) {
            return statDirect(file);
        }
        long[] memo = host.metaMemo.get(key);
        if (memo != null) return memo;
        long[] fresh = statDirect(file);
        host.metaMemo.put(key, fresh);
        return fresh;
    }

    public static long[] statDirect(File file) {
        long[] meta = new long[3];
        meta[0] = FileIconSizeOps.treatAsFolder(file) ? 1 : 0;
        // Read the date for folders too. Leaving it at 0 made every folder row
        // take the backend path and spawn a shell stat, which was far slower
        // than the local stat that already answers this.
        try {
            meta[2] = file.lastModified();
        } catch (Exception ignored) {
        }
        if (meta[0] == 0) {
            try {
                meta[1] = file.length();
            } catch (Exception ignored) {
            }
        }
        return meta;
    }
}
