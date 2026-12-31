package io.github.abdurazaaqmohammed.domain.apk;

import java.util.List;

import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;

/**
 * Pure decisions for staged archive entries.
 * Extracted verbatim from ui/apk/ApkResultHandler. No behavior changes.
 */
public class StagedEntryRules {

    /** Instance handle for UI callers; static-call sites are gate-banned. */
    public static final StagedEntryRules defaultInstance = new StagedEntryRules();

    /**
     * True when the base listing already holds a file entry for the target.
     * Original: ApkResultHandler#hasBaseEntry, lines 402-411.
     */
    public static boolean hasBaseEntry(List<ArchiveBrowseUtil.RawEntry> baseEntries, String targetEntry) {
        String norm = ArchiveStagingSession.normalizePath(targetEntry, false);
        for (ArchiveBrowseUtil.RawEntry re : baseEntries) {
            if (re != null && !re.isDirectory()
                    && ArchiveStagingSession.normalizePath(re.path(), false).equals(norm)) {
                return true;
            }
        }
        return false;
    }
}