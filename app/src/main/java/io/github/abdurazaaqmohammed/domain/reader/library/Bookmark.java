package io.github.abdurazaaqmohammed.domain.reader.library;

/** Immutable bookmark value matching the persisted bookmark fields. */
public final class Bookmark {
    public final int unit;
    public final float fraction;
    public final String label;
    public final long createdAt;

    public Bookmark(int unit, float fraction, String label, long createdAt) {
        this.unit = unit;
        this.fraction = fraction;
        this.label = label == null ? "" : label;
        this.createdAt = createdAt;
    }
}
