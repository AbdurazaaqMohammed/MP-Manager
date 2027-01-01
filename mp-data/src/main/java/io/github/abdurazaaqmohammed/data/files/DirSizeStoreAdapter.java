package io.github.abdurazaaqmohammed.data.files;

import io.github.abdurazaaqmohammed.data.prefs.DirSizeCache;
import io.github.abdurazaaqmohammed.domain.files.DirSizeStore;

import java.io.File;
import java.util.Collection;
import java.util.Map;

/** Adapts the legacy static DirSizeCache to the domain port. */
public final class DirSizeStoreAdapter implements DirSizeStore {
    public DirSizeStoreAdapter(android.content.Context context) {
        // Context lives in the adapter only; the port stays platform-free.
        DirSizeCache.init(context);
    }

    @Override public void preload() { DirSizeCache.preload(); }
    @Override public boolean isReady() { return DirSizeCache.isReady(); }
    @Override public Long peek(File dir) { return DirSizeCache.peek(dir); }
    @Override public boolean isInCooldown(File dir) { return DirSizeCache.isInCooldown(dir); }
    @Override public boolean isInCooldown(String path) { return DirSizeCache.isInCooldown(path); }
    @Override public void recordCooldown(String path, long durationMs) { DirSizeCache.recordCooldown(path, durationMs); }
    @Override public boolean isInFlight(String path) { return DirSizeCache.isInFlight(path); }
    @Override public boolean tryClaimScan(String path) { return DirSizeCache.tryClaimScan(path); }
    @Override public void releaseScan(String path) { DirSizeCache.releaseScan(path); }
    @Override public void releaseScans(Collection<String> paths) { DirSizeCache.releaseScans(paths); }
    @Override public void record(File dir, long size) { DirSizeCache.record(dir, size); }
    @Override public void recordBatch(Map<String, Long> batch) { DirSizeCache.recordBatch(batch); }
    @Override public void invalidate(File dir) { DirSizeCache.invalidate(dir); }
    @Override public void invalidatePrefix(File root) { DirSizeCache.invalidatePrefix(root); }
    @Override public void scheduleSave() { DirSizeCache.scheduleSave(); }
}
