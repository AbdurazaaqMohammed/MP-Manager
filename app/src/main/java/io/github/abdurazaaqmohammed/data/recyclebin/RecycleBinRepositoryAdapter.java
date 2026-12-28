package io.github.abdurazaaqmohammed.data.recyclebin;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinDeleteProgress;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinItem;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinRepositoryPort;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinRestoreResult;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinSizeStats;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.util.io.DirectoryStats;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Repository adapter over the existing recycle bin storage helper. */
public final class RecycleBinRepositoryAdapter implements RecycleBinRepositoryPort {

    private static final long STATS_TIMEOUT_MS = 15_000L;

    private final Context appContext;

    public RecycleBinRepositoryAdapter(Context context) {
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
    }

    @Override
    public List<RecycleBinItem> listItems() {
        return listItems(false);
    }

    @Override
    public List<RecycleBinItem> listItems(boolean withDirectorySizes) {
        List<RecycleBin.Entry> raw = RecycleBin.entries(appContext);
        int count = raw == null ? 0 : raw.size();
        List<ItemData> items = new ArrayList<>(count);
        List<Integer> dirIndices = new ArrayList<>();
        List<String> dirPaths = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            RecycleBin.Entry e = raw.get(i);
            File f = e.file;
            long size = f != null && f.isFile() ? f.length() : -1L;
            items.add(new ItemData(e, size));
            if (withDirectorySizes && f != null && f.isDirectory()) {
                dirIndices.add(i);
                dirPaths.add(f.getAbsolutePath());
            }
        }
        if (withDirectorySizes && !dirPaths.isEmpty()) {
            long[] measured = measureDirBytes(dirPaths, items, dirIndices);
            for (int k = 0; k < dirIndices.size(); k++) {
                int idx = dirIndices.get(k);
                ItemData prev = items.get(idx);
                items.set(idx, new ItemData(prev.entry, measured[k]));
            }
        }
        return new ArrayList<RecycleBinItem>(items);
    }

    private long[] measureDirBytes(List<String> dirPaths, List<ItemData> items,
                                   List<Integer> dirIndices) {
        long[] result = new long[dirPaths.size()];
        for (int i = 0; i < result.length; i++) result[i] = -1L;
        if (PrivilegeManager.Files.fileBackend(appContext) == PrivilegeManager.Backend.ROOT) {
            try {
                List<DirectoryStats> stats = PrivilegeManager.Native.stats(
                        appContext, dirPaths, new TransferControl(), STATS_TIMEOUT_MS);
                if (stats != null) {
                    for (int i = 0; i < result.length && i < stats.size(); i++) {
                        DirectoryStats ds = stats.get(i);
                        if (ds != null && ds.complete()) result[i] = ds.bytes();
                    }
                }
            } catch (Exception ignored) {
            }
        }
        for (int i = 0; i < result.length; i++) {
            if (result[i] < 0) {
                File dir = items.get(dirIndices.get(i)).entry.file;
                result[i] = sumTreeBytes(dir, 0);
            }
        }
        return result;
    }

    @Override
    public RecycleBinItem itemByKey(String key) {
        if (key == null) return null;
        for (RecycleBinItem item : listItems(false)) {
            if (key.equals(item.key())) return item;
        }
        return null;
    }

    @Override
    public long sizeOf(RecycleBinItem item) {
        File f = fileOf(item);
        if (f == null || !f.exists()) return -1L;
        if (f.isFile()) return Math.max(0L, f.length());
        if (PrivilegeManager.Files.fileBackend(appContext) == PrivilegeManager.Backend.ROOT) {
            try {
                List<DirectoryStats> stats = PrivilegeManager.Native.stats(
                        appContext, Collections.singletonList(f.getAbsolutePath()),
                        new TransferControl(), STATS_TIMEOUT_MS);
                if (stats != null && !stats.isEmpty()) {
                    DirectoryStats ds = stats.get(0);
                    if (ds != null && ds.complete()) return ds.bytes();
                }
            } catch (Exception ignored) {
            }
        }
        return sumTreeBytes(f, 0);
    }

    @Override
    public RecycleBinSizeStats measureStats(List<RecycleBinItem> items) {
        return measureStats(items, null);
    }

    @Override
    public RecycleBinSizeStats measureStats(List<RecycleBinItem> items, io.github.abdurazaaqmohammed.util.io.TransferControl control) {
        io.github.abdurazaaqmohammed.util.io.TransferControl effectiveControl = control != null ? control : new TransferControl();
        effectiveControl.checkpoint();
        PrivilegeManager.Backend backend = PrivilegeManager.Files.fileBackend(appContext);
        boolean rootBackend = backend == PrivilegeManager.Backend.ROOT;
        List<String> paths = new ArrayList<>();
        if (items != null) {
            for (RecycleBinItem item : items) {
                File f = fileOf(item);
                if (f != null) paths.add(f.getAbsolutePath());
            }
        }
        long sumEntries = 0L;
        long sumBytes = 0L;
        boolean exact = true;
        boolean computed = false;
        if (rootBackend && !paths.isEmpty()) {
            try {
                List<DirectoryStats> stats = PrivilegeManager.Native.stats(
                        appContext, paths, effectiveControl, STATS_TIMEOUT_MS);
                if (stats != null) {
                    computed = true;
                    for (DirectoryStats ds : stats) {
                        if (ds == null) {
                            exact = false;
                            continue;
                        }
                        sumEntries += ds.entries();
                        sumBytes += ds.bytes();
                        exact &= ds.complete();
                    }
                }
            } catch (io.github.abdurazaaqmohammed.util.io.TransferCancelledException e) {
                throw e;
            } catch (Exception e) {
                if (control != null && control.isCancelled()) effectiveControl.checkpoint();
                exact = false;
            }
        }
        boolean exactFinal = computed && exact;
        int knownTotal = exactFinal && sumEntries > 0 && sumEntries <= Integer.MAX_VALUE
                ? (int) sumEntries : 0;
        return new SizeStatsView(sumEntries, sumBytes, exactFinal, rootBackend, knownTotal);
    }

    @Override
    public boolean supportsEntryProgress() {
        PrivilegeManager.Backend backend = PrivilegeManager.Files.fileBackend(appContext);
        return backend != PrivilegeManager.Backend.SHIZUKU
                || PrivilegeManager.Native.isShizukuNativeReady(appContext);
    }

    @Override
    public RecycleBinRestoreResult restore(RecycleBinItem item) {
        RecycleBin.Entry entry = toEntry(item);
        if (entry == null) return null;
        RecycleBin.RestoreResult result = RecycleBin.restoreEntry(appContext, entry);
        return result == null ? null : new RestoreResultView(result);
    }

    @Override
    public int restoreAll(List<RecycleBinItem> items) {
        if (items == null || items.isEmpty()) return 0;
        int restored = 0;
        for (RecycleBinItem item : items) {
            if (item != null && item.originPath() != null && !item.originPath().isEmpty()
                    && restore(item) != null) {
                restored++;
            }
        }
        return restored;
    }

    @Override
    public int restoreByOrigins(Collection<String> originPaths, long minDeletedAt) {
        return RecycleBin.restoreByOrigins(appContext, originPaths, minDeletedAt);
    }

    @Override
    public boolean delete(RecycleBinItem item) {
        RecycleBin.Entry entry = toEntry(item);
        return entry != null && RecycleBin.deleteEntry(appContext, entry);
    }

    @Override
    public int deleteAll(List<RecycleBinItem> items) {
        return RecycleBin.deleteEntries(appContext, toEntries(items));
    }

    @Override
    public int deleteAll(List<RecycleBinItem> items, RecycleBinDeleteProgress progress) {
        return deleteAll(items, progress, null);
    }

    @Override
    public int deleteAll(List<RecycleBinItem> items, RecycleBinDeleteProgress progress, io.github.abdurazaaqmohammed.util.io.TransferControl control) {
        io.github.abdurazaaqmohammed.util.io.TransferControl effectiveControl = control != null ? control : new TransferControl();
        effectiveControl.checkpoint();
        List<RecycleBin.Entry> entries = toEntries(items);
        if (progress == null) return RecycleBin.deleteEntries(appContext, entries, null, effectiveControl);
        ShellProgress.Listener listener = new ShellProgress.Listener() {
            @Override
            public void onProgress(int filesDone, long bytesDone) {
                effectiveControl.checkpoint();
                progress.onProgress(filesDone, bytesDone, null);
            }

            @Override
            public void onProgress(int filesDone, long bytesDone, String currentItem) {
                effectiveControl.checkpoint();
                progress.onProgress(filesDone, bytesDone, currentItem);
            }
        };
        return RecycleBin.deleteEntries(appContext, entries, listener, effectiveControl);
    }

    @Override
    public void emptyBin() {
        RecycleBin.emptyBin(appContext);
    }

    @Override
    public int purgeExpired() {
        return RecycleBin.purgeExpired(appContext);
    }

    @Override
    public boolean rename(RecycleBinItem item, String newName) {
        RecycleBin.Entry entry = toEntry(item);
        return entry != null && RecycleBin.renameEntry(appContext, entry, newName);
    }

    @Override
    public boolean moveToBin(File file) {
        return RecycleBin.moveToBin(appContext, file);
    }

    @Override
    public boolean moveToBin(File file, String reason) {
        return RecycleBin.moveToBin(appContext, file, reason);
    }

    @Override
    public boolean isInsideBin(File file) {
        return RecycleBin.isInsideBin(appContext, file);
    }

    @Override
    public boolean containsBin(File file) {
        return RecycleBin.containsBin(appContext, file);
    }

    @Override
    public boolean cannotMoveToBin(File file) {
        return RecycleBin.cannotMoveToBin(appContext, file);
    }

    @Override
    public File binDir() {
        return RecycleBin.binDir(appContext);
    }

    @Override
    public File binDirPath() {
        return RecycleBin.binDirPath(appContext);
    }

    @Override
    public void setBinDir(String path) {
        RecycleBin.setBinDir(appContext, path);
    }

    @Override
    public String mode() {
        return RecycleBin.mode(appContext);
    }

    @Override
    public void setMode(String mode) {
        RecycleBin.setMode(appContext, mode);
    }

    @Override
    public boolean lastChoiceEnabled() {
        return RecycleBin.lastChoiceEnabled(appContext);
    }

    @Override
    public void setLastChoice(boolean enabled) {
        RecycleBin.setLastChoice(appContext, enabled);
    }

    @Override
    public int retentionDays() {
        return RecycleBin.retentionDays(appContext);
    }

    @Override
    public void setRetentionDays(int days) {
        RecycleBin.setRetentionDays(appContext, days);
    }

    @Override
    public boolean isFloating() {
        return RecycleBin.isFloating(appContext);
    }

    @Override
    public void setFloating(boolean floating) {
        RecycleBin.setFloating(appContext, floating);
    }

    private static long sumTreeBytes(File file, int depth) {
        if (file == null || depth > 32) return 0L;
        if (file.isFile()) return Math.max(0L, file.length());
        File[] kids = file.listFiles();
        if (kids == null) return 0L;
        long sum = 0L;
        for (File kid : kids) {
            if (kid != null) sum += sumTreeBytes(kid, depth + 1);
        }
        return sum;
    }

    private static File fileOf(RecycleBinItem item) {
        if (item == null) return null;
        if (item.file() != null) return item.file();
        String path = item.path();
        return path != null && !path.isEmpty() ? new File(path) : null;
    }

    private static RecycleBin.Entry toEntry(RecycleBinItem item) {
        if (item == null) return null;
        if (item instanceof ItemData) return ((ItemData) item).entry;
        File f = fileOf(item);
        if (f == null) return null;
        return new RecycleBin.Entry(f, item.originPath(), item.deletedAt(),
                item.reason(), item.lastModified());
    }

    private static List<RecycleBin.Entry> toEntries(List<RecycleBinItem> items) {
        List<RecycleBin.Entry> out = new ArrayList<>();
        if (items == null) return out;
        for (RecycleBinItem item : items) {
            RecycleBin.Entry entry = toEntry(item);
            if (entry != null) out.add(entry);
        }
        return out;
    }

    private static final class ItemData implements RecycleBinItem {
        final RecycleBin.Entry entry;
        private final long sizeBytes;

        ItemData(RecycleBin.Entry entry, long sizeBytes) {
            this.entry = entry;
            this.sizeBytes = sizeBytes;
        }

        @Override
        public File file() {
            return entry.file;
        }

        @Override
        public String path() {
            return entry.file != null ? entry.file.getAbsolutePath() : "";
        }

        @Override
        public String key() {
            return entry.file != null ? entry.file.getAbsolutePath() : displayName();
        }

        @Override
        public String displayName() {
            return entry.file != null ? entry.displayName() : "";
        }

        @Override
        public String originPath() {
            return entry.originPath;
        }

        @Override
        public long deletedAt() {
            return entry.deletedAt;
        }

        @Override
        public long lastModified() {
            return entry.lastModified;
        }

        @Override
        public String reason() {
            return entry.reason;
        }

        @Override
        public boolean isDirectory() {
            return entry.file != null && entry.file.isDirectory();
        }

        @Override
        public long size() {
            return sizeBytes;
        }
    }

    private static final class RestoreResultView implements RecycleBinRestoreResult {
        private final File restoredFile;
        private final boolean wasRenamed;

        RestoreResultView(RecycleBin.RestoreResult result) {
            this.restoredFile = result.restoredFile;
            this.wasRenamed = result.wasRenamed;
        }

        @Override
        public File restoredFile() {
            return restoredFile;
        }

        @Override
        public String restoredPath() {
            return restoredFile != null ? restoredFile.getAbsolutePath() : "";
        }

        @Override
        public boolean wasRenamed() {
            return wasRenamed;
        }
    }

    private static final class SizeStatsView implements RecycleBinSizeStats {
        private final long totalEntries;
        private final long totalBytes;
        private final boolean exact;
        private final boolean rootBackend;
        private final int knownTotalCount;

        SizeStatsView(long totalEntries, long totalBytes, boolean exact,
                      boolean rootBackend, int knownTotalCount) {
            this.totalEntries = totalEntries;
            this.totalBytes = totalBytes;
            this.exact = exact;
            this.rootBackend = rootBackend;
            this.knownTotalCount = knownTotalCount;
        }

        @Override
        public long totalEntries() {
            return totalEntries;
        }

        @Override
        public long totalBytes() {
            return totalBytes;
        }

        @Override
        public boolean exact() {
            return exact;
        }

        @Override
        public boolean rootBackend() {
            return rootBackend;
        }

        @Override
        public int knownTotalCount() {
            return knownTotalCount;
        }
    }
}
