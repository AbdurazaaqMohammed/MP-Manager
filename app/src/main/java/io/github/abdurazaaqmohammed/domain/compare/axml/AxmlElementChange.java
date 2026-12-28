package io.github.abdurazaaqmohammed.domain.compare.axml;

/** One element-level change inside a decoded XML document. */
public final class AxmlElementChange {
    public enum Kind { ADDED, REMOVED, MODIFIED }

    public final Kind kind;
    public final String path;
    public final String detail;
    public final int order;

    public AxmlElementChange(Kind kind, String path, String detail, int order) {
        this.kind = kind == null ? Kind.MODIFIED : kind;
        this.path = path == null ? "" : path;
        this.detail = detail == null ? "" : detail;
        this.order = order;
    }
}
