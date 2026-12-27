package io.github.abdurazaaqmohammed.domain.compare.hex;

/** One aligned byte run. Offsets are absolute in their own source. */
public final class HexRun {
    public static final int TYPE_EQUAL = 0;
    public static final int TYPE_MODIFIED = 1;
    public static final int TYPE_INSERT = 2;
    public static final int TYPE_DELETE = 3;

    public final int type;
    public final long aStart;
    public final long bStart;
    public final long aLength;
    public final long bLength;

    public HexRun(int type, long aStart, long bStart, long aLength, long bLength) {
        this.type = type;
        this.aStart = aStart;
        this.bStart = bStart;
        this.aLength = aLength;
        this.bLength = bLength;
    }
}
