package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Non-UI archive write-back, change detection, and staged edit operations. */
public interface ApkArchiveWriteback {

    boolean isWritableArchive(File archive);

    boolean hasArchiveEntry(File zipFile, String entryPath);

    boolean isEntryChanged(File zipFile, String entryPath, File candidate) throws IOException;

    boolean isFileContentDifferent(File a, File b) throws IOException;

    /** Applies additions via the incremental ZIP updater; false means fallback is needed and source is untouched. */
    boolean tryIncrementalUpdate(File zipFile, Map<String, File> additions) throws IOException;

    List<String> stageArchiveEntry(File archiveFile, String entryPath, File replacement,
                                   String outerArchivePath, String outerEntryPath) throws IOException;

    /** Commits staged session changes; true when SAVED, false when unchanged or nothing pending. */
    boolean commitStagedChanges(File archiveFile, String password) throws IOException;
}
