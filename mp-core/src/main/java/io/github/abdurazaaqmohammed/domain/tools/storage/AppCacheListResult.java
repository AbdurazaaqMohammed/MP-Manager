package io.github.abdurazaaqmohammed.domain.tools.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Result of loading application cache sizes plus the channels that were usable. */
public final class AppCacheListResult {
    public final List<AppCacheEntry> entries;
    public final boolean rootReady;
    public final boolean usageAccessGranted;
    public final boolean statsReady;
    public final boolean statsSupported;
    public final long totalCacheBytes;

    public AppCacheListResult(List<AppCacheEntry> entries, boolean rootReady,
                              boolean usageAccessGranted, boolean statsReady, boolean statsSupported) {
        List<AppCacheEntry> copy = entries == null ? new ArrayList<AppCacheEntry>() : new ArrayList<>(entries);
        this.entries = Collections.unmodifiableList(copy);
        this.rootReady = rootReady;
        this.usageAccessGranted = usageAccessGranted;
        this.statsReady = statsReady;
        this.statsSupported = statsSupported;
        long sum = 0L;
        for (AppCacheEntry entry : copy) sum += entry.cacheBytes;
        this.totalCacheBytes = sum;
    }

    /** True when usage access is the only missing piece needed to query caches without root. */
    public boolean needsUsageAccessGrant() {
        return statsSupported && !usageAccessGranted && !rootReady;
    }
}
