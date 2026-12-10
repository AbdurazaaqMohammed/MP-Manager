package io.github.abdurazaaqmohammed.util.archive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Outcome of an archive integrity run.
 *
 * <p>One {@link Entry} per checked file. A mismatch is a failed entry, not a
 * thrown error, so the UI can list every bad file after one pass. A fatal
 * error means the archive container itself could not be opened or listed.
 */
public final class ArchiveIntegrityReport {

    public final String archiveName;
    public final String format;
    public final List<Entry> entries;
    /** Container-level failure message, or {@code null} when listing worked. */
    public final String fatalError;
    public final boolean cancelled;
    public final long bytesChecked;
    public final long durationMs;

    public ArchiveIntegrityReport(String archiveName, String format, List<Entry> entries,
                                  String fatalError, boolean cancelled, long bytesChecked,
                                  long durationMs) {
        this.archiveName = archiveName;
        this.format = format;
        this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
        this.fatalError = fatalError;
        this.cancelled = cancelled;
        this.bytesChecked = bytesChecked;
        this.durationMs = durationMs;
    }

    public int failedCount() {
        int failed = 0;
        for (Entry entry : entries) {
            if (!entry.ok) failed++;
        }
        return failed;
    }

    public boolean isOk() {
        return fatalError == null && !cancelled && failedCount() == 0;
    }

    /** One checked entry. {@code expectedCrc} and {@code actualCrc} are -1 when unknown. */
    public static final class Entry {
        public final String path;
        public final long declaredSize;
        public final long bytesRead;
        public final long expectedCrc;
        public final long actualCrc;
        public final boolean ok;
        public final String error;

        public Entry(String path, long declaredSize, long bytesRead,
                     long expectedCrc, long actualCrc, boolean ok, String error) {
            this.path = path;
            this.declaredSize = declaredSize;
            this.bytesRead = bytesRead;
            this.expectedCrc = expectedCrc;
            this.actualCrc = actualCrc;
            this.ok = ok;
            this.error = error;
        }
    }
}
