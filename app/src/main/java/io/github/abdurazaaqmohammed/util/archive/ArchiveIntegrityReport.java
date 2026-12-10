package io.github.abdurazaaqmohammed.util.archive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Outcome of an archive integrity run.
 *
 * <p>One retained {@link Entry} per checked file, up to the checker's
 * retention cap. A mismatch is a failed entry, not a thrown error, so the UI
 * can list every bad file after one pass. A fatal error means the archive
 * container itself could not be opened or listed.
 *
 * <p>{@link #entries} is capped so a hostile archive with 10^5+ entries cannot
 * exhaust memory; {@link #totalChecked} and {@link #totalFailed} always carry
 * the true counts, and {@link #entriesTruncated} says when rows were dropped.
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
    /** Completed entries checked (ok + failed), whether retained or capped away. */
    public final int totalChecked;
    /** Failed entries among {@link #totalChecked}, whether retained or capped away. */
    public final int totalFailed;
    /** True when {@link #entries} holds fewer rows than {@link #totalChecked}. */
    public final boolean entriesTruncated;

    public ArchiveIntegrityReport(String archiveName, String format, List<Entry> entries,
                                  String fatalError, boolean cancelled, long bytesChecked,
                                  long durationMs) {
        this(archiveName, format, entries, fatalError, cancelled, bytesChecked, durationMs,
                entries.size(), countFailed(entries));
    }

    public ArchiveIntegrityReport(String archiveName, String format, List<Entry> entries,
                                  String fatalError, boolean cancelled, long bytesChecked,
                                  long durationMs, int totalChecked, int totalFailed) {
        this.archiveName = archiveName;
        this.format = format;
        this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
        this.fatalError = fatalError;
        this.cancelled = cancelled;
        this.bytesChecked = bytesChecked;
        this.durationMs = durationMs;
        this.totalChecked = Math.max(totalChecked, this.entries.size());
        this.totalFailed = Math.max(totalFailed, 0);
        this.entriesTruncated = this.totalChecked != this.entries.size();
    }

    private static int countFailed(List<Entry> entries) {
        int failed = 0;
        for (Entry entry : entries) {
            if (!entry.ok) failed++;
        }
        return failed;
    }

    /** True failed count, including failures whose rows were capped away. */
    public int failedCount() {
        return totalFailed;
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
