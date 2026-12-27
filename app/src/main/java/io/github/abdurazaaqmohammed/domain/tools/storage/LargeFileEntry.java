package io.github.abdurazaaqmohammed.domain.tools.storage;

import java.io.File;

/** One large file found by a storage scan, tagged with its type bucket key. */
public final class LargeFileEntry {
    public final File file;
    public final long size;
    public final String bucket;

    public LargeFileEntry(File file, long size, String bucket) {
        this.file = file;
        this.size = size;
        this.bucket = bucket == null ? "Other" : bucket;
    }
}
