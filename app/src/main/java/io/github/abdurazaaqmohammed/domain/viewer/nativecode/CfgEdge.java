package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** One control-flow edge between two basic block endpoints. */
public final class CfgEdge {
    public final Ref from;
    public final Ref to;
    public final CfgEdgeKind kind;
    public final boolean back;

    public CfgEdge(Ref from, Ref to, CfgEdgeKind kind, boolean back) {
        this.from = from;
        this.to = to;
        this.kind = kind;
        this.back = back;
    }

    /** Lightweight endpoint reference carrying block bounds. */
    public static final class Ref {
        public final long start;
        public final long end;

        public Ref(long start, long end) {
            this.start = start;
            this.end = end;
        }
    }
}
