package io.github.abdurazaaqmohammed.domain.recyclebin;

import java.io.File;

/** Pure value view of one trashed item and its saved record fields. */
public interface RecycleBinItem {
    File file();

    /** Absolute binned file path, never null. */
    String path();

    /** Stable selection key matching the binned absolute path (or display name when absent). */
    String key();

    String displayName();

    /** Original location before deletion, or null when unknown. */
    String originPath();

    long deletedAt();

    long lastModified();

    String reason();

    boolean isDirectory();

    /** Byte size when measured, or -1 when unknown or not yet measured. */
    long size();
}
