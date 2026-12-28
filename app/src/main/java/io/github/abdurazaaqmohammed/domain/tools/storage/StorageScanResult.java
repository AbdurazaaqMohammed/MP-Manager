package io.github.abdurazaaqmohammed.domain.tools.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable result of an external storage scan. */
public final class StorageScanResult {
    public final long filesScanned;
    public final Map<String, Long> buckets;
    public final long grandTotalBytes;
    public final List<LargeFileEntry> largestFiles;
    public final boolean cancelled;

    public StorageScanResult(long filesScanned, Map<String, Long> buckets, long grandTotalBytes,
                             List<LargeFileEntry> largestFiles, boolean cancelled) {
        this.filesScanned = filesScanned;
        Map<String, Long> bucketCopy = buckets == null
                ? new LinkedHashMap<String, Long>() : new LinkedHashMap<>(buckets);
        this.buckets = Collections.unmodifiableMap(bucketCopy);
        this.grandTotalBytes = grandTotalBytes;
        List<LargeFileEntry> filesCopy = largestFiles == null
                ? new ArrayList<LargeFileEntry>() : new ArrayList<>(largestFiles);
        this.largestFiles = Collections.unmodifiableList(filesCopy);
        this.cancelled = cancelled;
    }
}
