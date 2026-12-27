package io.github.abdurazaaqmohammed.domain.recyclebin;

/** Aggregate size and entry count summary for a batch of binned items. */
public interface RecycleBinSizeStats {
    long totalEntries();

    long totalBytes();

    boolean exact();

    boolean rootBackend();

    /** Known entry count suitable for a determinate progress bar, or 0 when unknown. */
    int knownTotalCount();
}
