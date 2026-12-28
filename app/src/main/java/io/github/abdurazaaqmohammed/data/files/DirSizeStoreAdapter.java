package io.github.abdurazaaqmohammed.data.files;

import io.github.abdurazaaqmohammed.data.prefs.DirSizeCache;
import io.github.abdurazaaqmohammed.domain.files.DirSizeStore;

import java.io.File;
import java.util.Map;

/** Adapts the legacy static DirSizeCache to the domain port. */
public final class DirSizeStoreAdapter implements DirSizeStore {
    @Override public Long peek(File dir) { return DirSizeCache.peek(dir); }
    @Override public void record(File dir, long size) { DirSizeCache.record(dir, size); }
    @Override public void recordBatch(Map<String, Long> batch) { DirSizeCache.recordBatch(batch); }
    @Override public void scheduleSave() { DirSizeCache.scheduleSave(); }
}