package io.github.abdu.ui.main;
// FileIconLoader folder size measurement, batching and scroll coalescing. Bodies move verbatim from FileIconLoader.
import io.github.abdu.domain.files.DirSizeStore;
import io.github.abdu.domain.settings.main.UiPrefsPort;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.privilege.internal.RootFile;
import io.github.abdu.privilege.internal.ShizukuFile;
import io.github.abdu.util.io.FileTreeStats;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.text.FileSize;
import android.view.View;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class FileIconSizeOps {
    static boolean treatAsFolder(File file) {
        try {
            if (file instanceof ShizukuFile || (file instanceof RootFile && ((RootFile) file).hasRootStat()))
                return file.isDirectory();
            if (file.isDirectory()) return file.exists();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean isGhostFile(File file) {
        try {
            if (file instanceof ShizukuFile || file instanceof RootFile) return false;
            return !file.exists();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isUserStorage(String path) {
        if (path == null) return false;
        return path.startsWith("/storage/")
                || path.startsWith("/sdcard")
                || path.startsWith("/mnt/media_rw/")
                || path.startsWith("/mnt/sdcard")
                || path.equals("/storage")
                || path.equals("/sdcard");
    }

    static boolean shouldMeasureFolder(FileIconLoader host, File file, int mode) {
        if (file == null || mode == UiPrefsPort.FOLDER_SIZE_NONE || !treatAsFolder(file)) return false;
        String path;
        try {
            path = file.getAbsolutePath();
        } catch (Exception e) {
            return false;
        }
        if (FileTreeStats.virtualFilesystem(path)) return false;
        if (mode == UiPrefsPort.FOLDER_SIZE_USER && !isUserStorage(path)) return false;
        return true;
    }

    /**
     * Upfront batch prefetcher called when an adapter binds a folder listing.
     * Measures uncached visible subdirectories first via one persistent {@code mpio serve}
     * batch round-trip (or Shizuku {@code dirSizeTree} fallback when unrooted),
     * then remaining folders in chunked low-priority slices.
     */
    static void prefetchListingSizes(FileIconLoader host, Object[] values) {
        if (host.cancelled || host.isInZip || values == null || values.length == 0) return;
        final int mode = FileIconThumbnailOps.uiPrefs().folderSizeMode();
        if (mode == UiPrefsPort.FOLDER_SIZE_NONE) return;
        final Object[] snapshot = values.clone();
        host.folderSizeService.execute(() -> {
            if (host.cancelled) return;
            List<File> candidates = new ArrayList<>();
            for (Object item : snapshot) {
                if (host.cancelled) return;
                if (item instanceof File f && shouldMeasureFolder(host, f, mode)) {
                    candidates.add(f);
                }
            }
            if (!candidates.isEmpty() && !host.cancelled) {
                runBatchPrefetch(host, candidates);
            }
        });
    }

    static void runBatchPrefetch(FileIconLoader host, List<File> candidates) {
        if (host.cancelled) return;
        Map<String, Long> cachedHits = new HashMap<>();
        List<File> uncached = new ArrayList<>();
        for (File dir : candidates) {
            if (host.cancelled) return;
            Long cached = FileIconRowStatsOps.store().peek(dir);
            if (cached != null) {
                cachedHits.put(dir.getAbsolutePath(), cached);
            } else if (!FileIconRowStatsOps.store().isInCooldown(dir)) {
                uncached.add(dir);
            }
        }
        if (!cachedHits.isEmpty()) {
            postApplyFolderSizes(host, cachedHits);
        }
        if (uncached.isEmpty() || host.cancelled) return;

        int endFirst = Math.min(FileIconLoader.SIZE_BATCH_FIRST_CHUNK, uncached.size());
        measureDirectoryBatch(host, uncached.subList(0, endFirst));
        for (int i = endFirst; i < uncached.size(); i += FileIconLoader.SIZE_BATCH_NEXT_CHUNK) {
            if (host.cancelled) return;
            int end = Math.min(i + FileIconLoader.SIZE_BATCH_NEXT_CHUNK, uncached.size());
            measureDirectoryBatch(host, uncached.subList(i, end));
        }
    }

    static void enqueueScrollFolder(FileIconLoader host, File file) {
        if (host.cancelled || file == null) return;
        String path = file.getAbsolutePath();
        synchronized (host.scrollBatchLock) {
            if (host.pendingScrollPaths.contains(path) || host.pendingScrollDirs.size() >= 64) return;
            host.pendingScrollPaths.add(path);
            host.pendingScrollDirs.add(file);
            if (host.scrollBatchFuture == null || host.scrollBatchFuture.isDone()) {
                host.scrollBatchFuture = host.folderSizeService.schedule(
                        () -> drainScrollBatch(host), FileIconLoader.SIZE_SCROLL_COALESCE_MS, TimeUnit.MILLISECONDS);
            }
        }
    }

    static void drainScrollBatch(FileIconLoader host) {
        List<File> batch;
        synchronized (host.scrollBatchLock) {
            host.scrollBatchFuture = null;
            if (host.pendingScrollDirs.isEmpty() || host.cancelled) {
                host.pendingScrollDirs.clear();
                host.pendingScrollPaths.clear();
                return;
            }
            batch = new ArrayList<>(host.pendingScrollDirs);
            host.pendingScrollDirs.clear();
            host.pendingScrollPaths.clear();
        }
        List<File> needed = new ArrayList<>(batch.size());
        Map<String, Long> hits = new HashMap<>();
        for (File dir : batch) {
            Long cached = FileIconRowStatsOps.store().peek(dir);
            if (cached != null) {
                hits.put(dir.getAbsolutePath(), cached);
            } else if (!FileIconRowStatsOps.store().isInCooldown(dir)) {
                needed.add(dir);
            }
        }
        if (!hits.isEmpty()) postApplyFolderSizes(host, hits);
        if (!needed.isEmpty() && !host.cancelled) measureDirectoryBatch(host, needed);
    }

    static void measureDirectoryBatch(FileIconLoader host, List<File> dirs) {
        if (host.cancelled || dirs == null || dirs.isEmpty()) return;
        List<File> claimed = new ArrayList<>(dirs.size());
        List<String> claimedPaths = new ArrayList<>(dirs.size());
        for (File d : dirs) {
            String p = d.getAbsolutePath();
            if (FileIconRowStatsOps.store().tryClaimScan(p)) {
                claimed.add(d);
                claimedPaths.add(p);
            }
        }
        if (claimed.isEmpty()) return;
        try {
            boolean needsElevatedProbe = (PrivilegeManager.Root.isRootMode(host.context)
                        && PrivilegeManager.Root.isRootAvailableCached(host.context))
                    || PrivilegeManager.active(host.context) == PrivilegeManager.Backend.ROOT;
            // Unreadable/system dirs only justify a live su probe when the user
            // already selected Root mode in Settings; never prompt on first launch.
            if (!needsElevatedProbe && PrivilegeManager.Root.isRootMode(host.context)) {
                for (File d : claimed) {
                    String p = d.getAbsolutePath();
                    if (!isUserStorage(p) || PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(p) || !d.canRead()) {
                        needsElevatedProbe = true;
                        break;
                    }
                }
            }
            boolean rootAvail = false;
            if (needsElevatedProbe) {
                try {
                    rootAvail = PrivilegeManager.Root.isRootAvailable(host.context);
                } catch (Exception ignored) {
                }
            }
            boolean useNativeBatch = rootAvail;
            if (!useNativeBatch) {
                boolean anyNeedsShizuku = false;
                for (File d : claimed) {
                    String p = d.getAbsolutePath();
                    if (!isUserStorage(p) || PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(p) || !d.canRead()) {
                        anyNeedsShizuku = true;
                        break;
                    }
                }
                if (anyNeedsShizuku
                        && PrivilegeManager.Files.fileBackendCached(host.context) == PrivilegeManager.Backend.SHIZUKU
                        && PrivilegeManager.Native.isShizukuNativeReady(host.context)) {
                    useNativeBatch = true;
                }
            }
            Map<String, Long> batchResolved = Collections.emptyMap();
            if (useNativeBatch) {
                final Map<String, Long> uiBuffer = new HashMap<>();
                final long[] lastFlushMs = {System.currentTimeMillis()};
                PrivilegeManager.Native.BatchResult batch =
                        PrivilegeManager.Native.measureSizesBatch(host.context, claimedPaths, 500L, 2000L,
                                (path, bytes) -> {
                                    FileIconRowStatsOps.store().record(new File(path), bytes);
                                    if (!host.cancelled) {
                                        uiBuffer.put(path, bytes);
                                        long now = System.currentTimeMillis();
                                        if (now - lastFlushMs[0] >= 80L) {
                                            lastFlushMs[0] = now;
                                            Map<String, Long> flush = new HashMap<>(uiBuffer);
                                            uiBuffer.clear();
                                            postApplyFolderSizes(host, flush);
                                        }
                                    }
                                });
                if (!host.cancelled && !uiBuffer.isEmpty()) {
                    postApplyFolderSizes(host, new HashMap<>(uiBuffer));
                    uiBuffer.clear();
                }
                if (!batch.sizes().isEmpty()) {
                    FileIconRowStatsOps.store().scheduleSave();
                }
                for (String t : batch.timedOut()) {
                    FileIconRowStatsOps.store().recordCooldown(t, DirSizeStore.COOLDOWN_TIMEOUT_MS);
                }
                for (String f : batch.failed()) {
                    FileIconRowStatsOps.store().recordCooldown(f, DirSizeStore.COOLDOWN_ERROR_MS);
                }
                if (batch.sizes() != null) batchResolved = batch.sizes();
                if (batchResolved.keySet().containsAll(claimedPaths)) {
                    return;
                }
                // Partial batch (some timed out / failed / missing): fall
                // through to the fallback below for the unresolved paths
                // instead of dropping them.
            }

            // Unrooted/fallback path: try parent tree once via Shizuku per parent across chunks,
            // then local stack walk for normal app-readable folders.
            Map<String, Long> resolved = new HashMap<>();
            List<File> remaining = new ArrayList<>();
            for (File d : claimed) {
                if (host.cancelled) return;
                String p = d.getAbsolutePath();
                if (batchResolved.containsKey(p)) continue;
                boolean needsShell = !isUserStorage(p)
                        || PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(p)
                        || !d.canRead();
                if (!needsShell) {
                    long sz = calculateLocalFolderSize(d);
                    if (sz >= 0L) {
                        resolved.put(p, sz);
                        postApplyFolderSizes(host, java.util.Collections.singletonMap(p, sz));
                    } else {
                        FileIconRowStatsOps.store().recordCooldown(p, DirSizeStore.COOLDOWN_TIMEOUT_MS);
                    }
                    continue;
                }
                File parent = d.getParentFile();
                if (parent != null && host.queriedTreeParents.add(parent.getAbsolutePath())) {
                    Map<String, Long> tree = PrivilegeManager.Files.dirSizeTree(host.context, parent.getAbsolutePath());
                    if (tree != null && !tree.isEmpty()) {
                        resolved.putAll(tree);
                        postApplyFolderSizes(host, tree);
                    }
                }
                if (!resolved.containsKey(p)) {
                    Long treeCached = FileIconRowStatsOps.store().peek(d);
                    if (treeCached != null) {
                        resolved.put(p, treeCached);
                        postApplyFolderSizes(host, java.util.Collections.singletonMap(p, treeCached));
                    } else {
                        remaining.add(d);
                    }
                }
            }
            for (File d : remaining) {
                if (host.cancelled) return;
                String p = d.getAbsolutePath();
                long du = PrivilegeManager.Files.dirSize(host.context, p);
                if (du >= 0L) {
                    resolved.put(p, du);
                    postApplyFolderSizes(host, java.util.Collections.singletonMap(p, du));
                } else {
                    FileIconRowStatsOps.store().recordCooldown(p,
                            du == PrivilegeManager.Native.DIR_SIZE_TIMED_OUT
                                    ? DirSizeStore.COOLDOWN_TIMEOUT_MS
                                    : DirSizeStore.COOLDOWN_ERROR_MS);
                }
            }
            if (!resolved.isEmpty()) {
                FileIconRowStatsOps.store().recordBatch(resolved);
            }
        } finally {
            FileIconRowStatsOps.store().releaseScans(claimedPaths);
        }
    }

    static void postApplyFolderSizes(FileIconLoader host, Map<String, Long> sizes) {
        if (host.cancelled || sizes == null || sizes.isEmpty()) return;
        AppExecutors.runOnUiIfAlive(host.context, () -> {
            if (host.cancelled) return;
            Iterator<Map.Entry<TextView, FileIconLoader.PendingFolderRow>> it = host.pendingFolderRows.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<TextView, FileIconLoader.PendingFolderRow> entry = it.next();
                TextView tv = entry.getKey();
                FileIconLoader.PendingFolderRow row = entry.getValue();
                if (tv == null || row == null || !row.path.equals(tv.getTag())) {
                    it.remove();
                    continue;
                }
                Long sz = sizes.get(row.path);
                if (sz != null && sz >= 0L) {
                    tv.setText(new StringBuilder(row.prefix)
                            .append(' ')
                            .append(FileSize.getHumanReadableFileSize(sz)));
                    it.remove();
                }
            }
        });
    }

    static void showFolderSizeAndDate(FileIconLoader host, File file, TextView fileDateView, String dateStr) {
        fileDateView.setVisibility(View.VISIBLE);
        FileIconRowStatsOps.applyDateTextSize(host, fileDateView);
        if (file == null) {
            host.pendingFolderRows.remove(fileDateView);
            fileDateView.setText(dateStr);
            return;
        }
        int mode = FileIconThumbnailOps.uiPrefs().folderSizeMode();
        if (mode == UiPrefsPort.FOLDER_SIZE_NONE) {
            host.pendingFolderRows.remove(fileDateView);
            fileDateView.setText(dateStr);
            return;
        }
        String path = file.getAbsolutePath();
        if (mode == UiPrefsPort.FOLDER_SIZE_USER && !isUserStorage(path)) {
            host.pendingFolderRows.remove(fileDateView);
            fileDateView.setText(dateStr);
            return;
        }
        Long cached = FileIconRowStatsOps.store().peek(file);
        if (cached != null) {
            host.pendingFolderRows.remove(fileDateView);
            fileDateView.setTag(null);
            fileDateView.setText(new StringBuilder(dateStr).append(' ').append(FileSize.getHumanReadableFileSize(cached)));
            return;
        }
        fileDateView.setText(dateStr);
        if (!shouldMeasureFolder(host, file, mode) || FileIconRowStatsOps.store().isInCooldown(path)) {
            host.pendingFolderRows.remove(fileDateView);
            return;
        }
        fileDateView.setTag(path);
        host.pendingFolderRows.put(fileDateView, new FileIconLoader.PendingFolderRow(file, path, dateStr));
        if (FileIconRowStatsOps.store().isReady() && !FileIconRowStatsOps.store().isInFlight(path)) {
            enqueueScrollFolder(host, file);
        }
    }

    static long calculateLocalFolderSize(File dir) {
        if (dir == null || !treatAsFolder(dir)) return 0;
        String path = dir.getAbsolutePath();
        if (FileTreeStats.virtualFilesystem(path)) return 0;
        if (!dir.canRead()) return -1;
        long deadline = System.currentTimeMillis() + FileIconLoader.SIZE_WALK_MAX_TIME_MS;
        ArrayDeque<File> stack = new ArrayDeque<>();
        stack.push(dir);
        long total = 0;
        int visited = 0;
        boolean rootChecked = false;
        while (!stack.isEmpty()) {
            if (++visited > FileIconLoader.SIZE_WALK_MAX_ENTRIES || System.currentTimeMillis() > deadline) return -1;
            File f = stack.pop();
            File[] children;
            try {
                children = f.listFiles();
            } catch (Exception e) {
                children = null;
            }
            if (!rootChecked) {
                rootChecked = true;
                if (children == null) return -1; // Unreadable root directory should never be treated as 0B
            }
            if (children == null) return -1;
            for (File c : children) {
                if (c == null) continue;
                if (FileUtils.isSymlink(c)) continue;
                if (c.isDirectory()) {
                    stack.push(c);
                } else {
                    total += c.length();
                }
            }
        }
        return total;
    }
}