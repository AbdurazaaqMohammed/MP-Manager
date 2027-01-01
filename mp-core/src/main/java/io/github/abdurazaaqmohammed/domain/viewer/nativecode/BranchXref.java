package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** One intra-function branch or call reference to another address. */
public final class BranchXref {
    public final long from;
    public final long to;
    /** One of the XREF_CALL, XREF_JUMP, or XREF_DATA constants on the port. */
    public final int kind;

    public BranchXref(long from, long to, int kind) {
        this.from = from;
        this.to = to;
        this.kind = kind;
    }
}
