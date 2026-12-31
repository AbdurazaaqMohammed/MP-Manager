package io.github.abdurazaaqmohammed.util.archive;

import java.io.File;

/** Outer-archive browse position: the zip and the entry path inside it. */
public record ArchiveParent(File outerZip, String entryPath) {
    public String parentDir() {
        return ArchiveBrowseUtil.parentDirOf(entryPath);
    }

    public String entryName() {
        return ArchiveBrowseUtil.entryNameOf(entryPath);
    }
}
