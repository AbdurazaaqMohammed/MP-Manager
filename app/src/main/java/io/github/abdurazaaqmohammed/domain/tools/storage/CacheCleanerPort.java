package io.github.abdurazaaqmohammed.domain.tools.storage;

import java.util.List;
import java.util.Map;

/**
 * Non-service cache statistics, cleanup parameters, and privileged cache path
 * cleaning. The accessibility automation queue itself stays outside this port.
 */
public interface CacheCleanerPort {
    /** Persisted clear mode: 0 for root shell cleanup, 1 for accessibility cleanup. */
    int getClearMode();

    /** Persists the clear mode (0 for root shell, 1 for accessibility). */
    void setClearMode(int mode);

    /** Standard cache directory paths for a package. */
    List<String> cacheDirsForPackage(String packageName);

    /** Parses {@code du -k} style lines into package-to-byte totals scaled by {@code factor}. */
    Map<String, Long> parseCacheDuOutput(String output, long factor);

    /** True when root shell execution is currently ready. */
    boolean isRootReady();

    /** True when storage usage-stats access is granted. */
    boolean hasUsageAccess();

    /** Reads package cache directory sizes through elevated disk usage. Call on a worker thread. */
    Map<String, Long> readRootCacheSizes();

    /**
     * Lists installed applications with known cache sizes sorted by size descending,
     * preferring storage stats and falling back to root disk usage. Call on a worker thread.
     */
    AppCacheListResult listAppCaches();

    /** Removes cache directories for the given packages through elevated shell. Call on a worker thread. */
    CacheClearResult clearCaches(List<String> packageNames);

    /** Empties the standard cache directories of one package without leftover checks. Call on a worker thread. */
    boolean emptyPackageCacheDirs(String packageName);
}
