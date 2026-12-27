package io.github.abdurazaaqmohammed.domain.compare.elf;

/** One added, removed, or changed ELF section, symbol, or function. */
public final class ElfChange {
    public enum Kind { ADDED, REMOVED, CHANGED }

    public final Kind kind;
    public final String key;
    public final String left;
    public final String right;
    public final String detail;

    public ElfChange(Kind kind, String key, String left, String right, String detail) {
        this.kind = kind == null ? Kind.CHANGED : kind;
        this.key = key == null ? "" : key;
        this.left = left == null ? "" : left;
        this.right = right == null ? "" : right;
        this.detail = detail == null ? "" : detail;
    }

    public String symbol() {
        return kind == Kind.ADDED ? "+" : kind == Kind.REMOVED ? "-" : "~";
    }
}
