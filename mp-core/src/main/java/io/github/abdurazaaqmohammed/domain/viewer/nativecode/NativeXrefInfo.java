package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** One cross-reference edge found during native analysis. */
public final class NativeXrefInfo {
    public final long from;
    public final long to;
    public final int kind;

    public NativeXrefInfo(long from, long to, int kind) {
        this.from = from;
        this.to = to;
        this.kind = kind;
    }
}
