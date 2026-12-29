package io.github.abdurazaaqmohammed.domain.files;

import java.io.File;
import java.util.Collection;
import java.util.Map;

/**
 * Persistent folder-size cache. Implementations live in the data layer.
 * Face covers the scan lifecycle the file-list loaders need: cooldowns,
 * in-flight claims, preloading and invalidation.
 */
public interface DirSizeStore {
    /** Milliseconds a fresh measurement suppresses re-walks. */
    long COOLDOWN_TIMEOUT_MS = 2L * 60 * 1000L;
    /** Milliseconds a failed measurement suppresses re-walks. */
    long COOLDOWN_ERROR_MS = 90L * 1000L;

    void preload();
    boolean isReady();
    Long peek(File dir);
    boolean isInCooldown(File dir);
    boolean isInCooldown(String path);
    void recordCooldown(String path, long durationMs);
    boolean isInFlight(String path);
    boolean tryClaimScan(String path);
    void releaseScan(String path);
    void releaseScans(Collection<String> paths);
    void record(File dir, long size);
    void recordBatch(Map<String, Long> batch);
    void invalidate(File dir);
    void invalidatePrefix(File root);
    void scheduleSave();
}
