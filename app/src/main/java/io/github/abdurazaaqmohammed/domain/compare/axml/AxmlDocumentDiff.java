package io.github.abdurazaaqmohammed.domain.compare.axml;

/** Decoded document texts plus their element-level diff. */
public final class AxmlDocumentDiff {
    public final String decoded1;
    public final String decoded2;
    public final AxmlDiffResult diff;

    public AxmlDocumentDiff(String decoded1, String decoded2, AxmlDiffResult diff) {
        this.decoded1 = decoded1 == null ? "" : decoded1;
        this.decoded2 = decoded2 == null ? "" : decoded2;
        this.diff = diff;
    }
}
