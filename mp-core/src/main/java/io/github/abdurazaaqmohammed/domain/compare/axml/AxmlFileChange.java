package io.github.abdurazaaqmohammed.domain.compare.axml;

/** One added, removed, or CRC-modified XML entry inside an archive. */
public final class AxmlFileChange {
    public enum Kind { MODIFIED, ADDED, REMOVED }

    public final String path;
    public final Kind kind;
    public final long oldSize;
    public final long newSize;

    public AxmlFileChange(String path, Kind kind, long oldSize, long newSize) {
        this.path = path == null ? "" : path;
        this.kind = kind == null ? Kind.MODIFIED : kind;
        this.oldSize = oldSize;
        this.newSize = newSize;
    }

    public long sizeDelta() {
        return newSize - oldSize;
    }
}
