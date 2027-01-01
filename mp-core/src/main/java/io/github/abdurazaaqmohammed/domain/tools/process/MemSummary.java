package io.github.abdurazaaqmohammed.domain.tools.process;

/** Immutable system RAM summary in kilobytes. */
public final class MemSummary {
    public final long totalKb;
    public final long availableKb;
    public final long usedKb;

    public MemSummary(long totalKb, long availableKb) {
        this.totalKb = Math.max(0L, totalKb);
        this.availableKb = Math.max(0L, Math.min(this.totalKb, availableKb));
        this.usedKb = Math.max(0L, this.totalKb - this.availableKb);
    }
}
