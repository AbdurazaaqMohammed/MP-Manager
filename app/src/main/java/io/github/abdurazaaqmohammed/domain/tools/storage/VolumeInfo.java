package io.github.abdurazaaqmohammed.domain.tools.storage;

/** Immutable storage volume capacity and mount metadata. */
public final class VolumeInfo {
    public final String name;
    public final String path;
    public final long totalBytes;
    public final long freeBytes;
    public final long usedBytes;
    public final String description;
    public final String volumeUuid;
    public final String grantedTreeUri;

    public VolumeInfo(String name, String path, long totalBytes, long freeBytes, long usedBytes,
                      String description, String volumeUuid, String grantedTreeUri) {
        this.name = name;
        this.path = path;
        this.totalBytes = totalBytes;
        this.freeBytes = freeBytes;
        this.usedBytes = usedBytes;
        this.description = description;
        this.volumeUuid = volumeUuid;
        this.grantedTreeUri = grantedTreeUri;
    }

    /** Used percentage in the range 0..100, or 0 when capacity is unknown. */
    public int usedPercent() {
        if (totalBytes <= 0) return 0;
        return (int) Math.max(0, Math.min(100, usedBytes * 100.0 / totalBytes));
    }
}
