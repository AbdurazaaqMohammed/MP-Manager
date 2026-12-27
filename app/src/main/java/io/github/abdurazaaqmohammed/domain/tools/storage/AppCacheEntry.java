package io.github.abdurazaaqmohammed.domain.tools.storage;

/** One application's measured cache size. */
public final class AppCacheEntry {
    public final String packageName;
    public final String label;
    public final long cacheBytes;

    public AppCacheEntry(String packageName, String label, long cacheBytes) {
        this.packageName = packageName;
        this.label = label == null ? packageName : label;
        this.cacheBytes = cacheBytes;
    }
}
