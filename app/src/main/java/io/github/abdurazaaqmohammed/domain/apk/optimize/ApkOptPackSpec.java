package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Immutable download metadata for a pinned tool pack archive. */
public final class ApkOptPackSpec {
    private final String url;
    private final long size;
    private final String sha256;
    private final String cacheName;

    public ApkOptPackSpec(String url, long size, String sha256, String cacheName) {
        this.url = url;
        this.size = size;
        this.sha256 = sha256;
        this.cacheName = cacheName;
    }

    public String getUrl() {
        return url;
    }

    public long getSize() {
        return size;
    }

    public String getSha256() {
        return sha256;
    }

    public String getCacheName() {
        return cacheName;
    }
}
