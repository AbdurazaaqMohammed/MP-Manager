package io.github.abdurazaaqmohammed.domain.tools.storage;

import java.io.File;
import java.util.List;

/** Storage volume queries, external storage scanning, and file deletion port. */
public interface StorageStatsPort {
    /** Returns mounted and visible volumes with capacity figures. Call on a worker thread. */
    List<VolumeInfo> listVolumes();

    /** Scans external storage without progress callbacks. Call on a worker thread. */
    StorageScanResult scanExternalStorage();

    /**
     * Scans external storage and reports progress through {@code listener}.
     * A null listener scans without callbacks. Call on a worker thread.
     */
    StorageScanResult scanExternalStorage(StorageScanListener listener);

    /** Maps a file name to its storage type bucket key such as Images or Other. */
    String bucketForFileName(String fileName);

    /** Deletes one file, trying elevated deletion first when configured. Call on a worker thread. */
    boolean deleteFile(File file);

    /** Deletes a batch of files. Call on a worker thread. */
    DeleteSummary deleteFiles(List<File> files);
}
