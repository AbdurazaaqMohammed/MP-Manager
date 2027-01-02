package io.github.abdu.ui.main;
// FileIconLoader per-row stat, date and permission rendering. Bodies move verbatim from FileIconLoader.
import io.github.abdu.domain.settings.main.UiPrefsPort;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.privilege.internal.RootFile;
import io.github.abdu.privilege.internal.ShizukuFile;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.text.FilePermissions;
import android.view.View;
import android.widget.TextView;
import java.io.File;

public final class FileIconStatsOps {
    static void releasePending(String tag) {
        synchronized (FileIconLoader.STATS_LOCK) {
            FileIconLoader.pendingStats.remove(tag);
        }
    }

    static void showFileStatsAsync(FileIconLoader host, File file, TextView fileDateView) {
        String tag = file.getAbsolutePath();
        Long cachedSize = host.sizeCache.get(tag);
        Long cachedMtime = host.mtimeCache.get(tag);
        if (cachedSize != null && cachedMtime != null) {
            fileDateView.setTag(null);
            if (cachedSize > 0 || cachedMtime > 0) {
                FileIconRowStatsOps.showFileStats(host, file, fileDateView, cachedSize, cachedMtime);
                FileIconRowStatsOps.maybeFetchPerms(host, file, fileDateView, cachedSize, cachedMtime);
            } else {
                fileDateView.setVisibility(View.INVISIBLE);
            }
            return;
        }
        fileDateView.setVisibility(View.INVISIBLE);
        fileDateView.setTag(tag);
        if (!FileIconRowStatsOps.claimBackendStatSlot(host, tag)) return;
        synchronized (FileIconLoader.STATS_LOCK) {
            // A shell stat per row per bind is what made /vendor crawl, so only
            // one lookup per path may be in flight and failures are cached too.
            if (!FileIconLoader.pendingStats.add(tag)) return;
        }
        host.backendStatService.execute(() -> {
            if (!tag.equals(fileDateView.getTag())) {
                releasePending(tag);
                return;
            }
            long size = -1;
            long mtime = 0;
            boolean usedSingleStat = false;
            try {
                if (PrivilegeManager.Root.isRootAvailable(host.context)) {
                    PrivilegeManager.Root.StatInfo st = PrivilegeManager.Root.statInfo(host.context, tag);
                    if (st != null && st.exists()) {
                        usedSingleStat = true;
                        size = st.isDirectory() ? 0L : Math.max(0L, st.length());
                        mtime = Math.max(0L, st.lastModified());
                        if (host.showPerms && !FileIconSizeOps.isUserStorage(tag) && host.permMemo.get(tag) == null) {
                            String resolved = st.mode() != null ? FilePermissions.formatOctal(st.mode()) : null;
                            host.permMemo.put(tag, resolved != null ? resolved : "");
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            if (!usedSingleStat) {
                try {
                    size = PrivilegeManager.Files.getSize(host.context, tag);
                } catch (Exception ignored) {}
                try {
                    mtime = PrivilegeManager.Files.getMtime(host.context, tag);
                } catch (Exception ignored) {}
                // Piggyback the permission lookup on the same backend round trip
                // instead of queueing a second shell stat for the row.
                if (host.showPerms && !FileIconSizeOps.isUserStorage(tag) && host.permMemo.get(tag) == null) {
                    String resolved = FileIconRowStatsOps.backendPermissions(host, tag);
                    host.permMemo.put(tag, resolved != null ? resolved : "");
                }
            }
            releasePending(tag);
            host.sizeCache.put(tag, size);
            host.mtimeCache.put(tag, mtime);
            if (!tag.equals(fileDateView.getTag())) return;
            // Memoize the negative result too. Empty files stat as 0/0, and
            // without this every rebind of an empty root-only row asked the
            // backend again, spending two shell spawns each time.
            long[] memo = new long[]{0, Math.max(0, size), Math.max(0, mtime)};
            host.metaMemo.put(tag, memo);
            if (size <= 0 && mtime <= 0) return;
            final long finalSize = memo[1];
            final long finalMtime = memo[2];
            AppExecutors.runOnUiIfAlive(host.context, () -> {
                if (tag.equals(fileDateView.getTag())) FileIconRowStatsOps.showFileStats(host, file, fileDateView, finalSize, finalMtime);
            });
        });
    }

    static void showFolderDate(FileIconLoader host, File file, TextView fileDateView, long[] meta) {
        long mtime = meta[2];
        // Permissions option: folders outside user storage show permissions
        // instead of the date (size still follows its own mode).
        if (host.showPerms) {
            String path;
            try {
                path = file.getAbsolutePath();
            } catch (Exception e) {
                path = null;
            }
            if (path != null && !FileIconSizeOps.isUserStorage(path)) {
                String perms = FileIconRowStatsOps.permOf(host, file, path);
                if (perms != null) {
                    fileDateView.setTag(null);
                    FileIconRowStatsOps.renderFolderDetail(host, file, fileDateView, perms);
                    return;
                }
                if (host.permMemo.get(path) == null) {
                    if (!FileIconRowStatsOps.canElevateStats(host)) {
                        host.permMemo.put(path, "");
                    } else {
                        // Unknown so far: one budgeted backend lookup owns the
                        // row and falls back to the date logic below on failure
                        // or for later rebinds.
                        fileDateView.setVisibility(View.INVISIBLE);
                        FileIconRowStatsOps.requestBackendPerms(host, file, path, fileDateView, 0, mtime);
                        return;
                    }
                }
            }
        }
        int sizeMode = FileIconThumbnailOps.uiPrefs().folderSizeMode();
        if (sizeMode == UiPrefsPort.FOLDER_SIZE_NONE) {
            // "Never": date-only row
            fileDateView.setTag(null);
            if (mtime > 0) {
                fileDateView.setVisibility(View.VISIBLE);
                FileIconRowStatsOps.applyDateTextSize(host, fileDateView);
                fileDateView.setText(FileIconThumbnailOps.uiPrefs().formatDate(host.datePattern, mtime));
                return;
            }
        } else if (mtime > 0) {
            fileDateView.setTag(null);
            FileIconSizeOps.showFolderSizeAndDate(host, file, fileDateView, FileIconThumbnailOps.uiPrefs().formatDate(host.datePattern, mtime));
            return;
        }

        String tag = file.getAbsolutePath();
        Long cached = host.mtimeCache.get(tag);
        if (cached != null && cached > 0) {
            fileDateView.setTag(null);
            if (sizeMode == UiPrefsPort.FOLDER_SIZE_NONE) {
                fileDateView.setVisibility(View.VISIBLE);
                FileIconRowStatsOps.applyDateTextSize(host, fileDateView);
                fileDateView.setText(FileIconThumbnailOps.uiPrefs().formatDate(host.datePattern, cached));
            } else {
                FileIconSizeOps.showFolderSizeAndDate(host, file, fileDateView, FileIconThumbnailOps.uiPrefs().formatDate(host.datePattern, cached));
            }
            return;
        }

        boolean canElevate = FileIconRowStatsOps.canElevateStats(host)
                && !(file instanceof RootFile rf && rf.hasRootStat())
                && !(file instanceof ShizukuFile sf && sf.hasStat());

        if (!canElevate) {
            fileDateView.setTag(null);
            fileDateView.setVisibility(View.INVISIBLE);
            return;
        }

        fileDateView.setVisibility(View.INVISIBLE);
        fileDateView.setTag(tag);
        if (!FileIconRowStatsOps.claimBackendStatSlot(host, tag)) return;
        synchronized (FileIconLoader.STATS_LOCK) {
            if (!FileIconLoader.pendingStats.add(tag)) return;
        }
        host.backendStatService.execute(() -> {
            if (!tag.equals(fileDateView.getTag())) {
                releasePending(tag);
                return;
            }
            long m = 0;
            try {
                m = PrivilegeManager.Files.getMtime(host.context, tag);
            } catch (Exception ignored) {}
            releasePending(tag);
            host.mtimeCache.put(tag, m);
            if (m <= 0 || !tag.equals(fileDateView.getTag())) return;
            long[] memo = host.metaMemo.get(tag);
            if (memo != null) memo[2] = m;
            final long finalM = m;
            AppExecutors.runOnUiIfAlive(host.context, () -> {
                if (tag.equals(fileDateView.getTag())) {
                    if (sizeMode == UiPrefsPort.FOLDER_SIZE_NONE) {
                        fileDateView.setVisibility(View.VISIBLE);
                        FileIconRowStatsOps.applyDateTextSize(host, fileDateView);
                        fileDateView.setText(FileIconThumbnailOps.uiPrefs().formatDate(host.datePattern, finalM));
                    } else {
                        FileIconSizeOps.showFolderSizeAndDate(host, file, fileDateView, FileIconThumbnailOps.uiPrefs().formatDate(host.datePattern, finalM));
                    }
                }
            });
        });
    }
}