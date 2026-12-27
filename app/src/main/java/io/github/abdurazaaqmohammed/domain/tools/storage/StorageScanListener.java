package io.github.abdurazaaqmohammed.domain.tools.storage;

/** Optional progress and cancellation callback for a storage scan. */
public interface StorageScanListener {
    /** Returns true when the caller wants the scan to stop early. */
    boolean isCancelled();

    /** Called periodically on the scanning thread with the scanned file count. */
    void onProgress(long filesScanned);
}
