package io.github.abdurazaaqmohammed.domain.recyclebin;

import java.io.File;

/** Result of restoring one trashed item back to storage. */
public interface RecycleBinRestoreResult {
    File restoredFile();

    String restoredPath();

    boolean wasRenamed();
}
