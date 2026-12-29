package io.github.abdurazaaqmohammed.domain.files;

/**
 * Pure decision logic extracted from the UI-layer file operations helper.
 *
 * <p>Each method returns a boolean or int based only on the supplied
 * parameters.  No I/O, no platform classes, no external state.</p>
 *
 * <p>Update-mode constants match {@code FileOperationsHelper}:
 * <ul>
 *   <li>0 = REPLACE_ALL -- always stage / replace</li>
 *   <li>1 = UPDATE_AND_REPLACE -- only when source is newer</li>
 *   <li>2 = SKIP_ALL -- only when no existing entry</li>
 * </ul>
 *
 * <p>Conflict-action constants match {@code CopyConflictDialog}:
 * <ul>
 *   <li>0 = ACTION_REPLACE</li>
 *   <li>1 = ACTION_SKIP</li>
 *   <li>2 = ACTION_KEEP_BOTH</li>
 * </ul>
 */
public final class OperationConfirmRules {

    /** Standard replacement of an existing file by the same name. */
    public static final int ACTION_REPLACE = 0;
    /** Do not write the destination; leave the existing file untouched. */
    public static final int ACTION_SKIP = 1;
    /** Write under a duplicate name derived from the source name. */
    public static final int ACTION_KEEP_BOTH = 2;

    /** Always replace: write even when an existing entry is present. */
    public static final int UPDATE_MODE_REPLACE_ALL = 0;

    /** Only update: replace the existing entry when the source is newer. */
    public static final int UPDATE_MODE_UPDATE_AND_REPLACE = 1;

    /** Never replace: skip when an existing entry is present. */
    public static final int UPDATE_MODE_SKIP_ALL = 2;

    /** Singleton shared across all callers (mirrors the helper pattern). */
    public static final OperationConfirmRules defaultInstance = new OperationConfirmRules();

    /**
     * Decide whether to stage a file for addition to a zip archive.
     *
     * <p>Equivalent to the decision part of
     * {@code FileOperationsHelper.shouldStageAdd} (original line 1961).</p>
     *
     * @param hasExistingEntry {@code true} when the archive already contains
     *     an entry with the target name or a child path.
     * @param existingTime     Modification time of the existing entry, or
     *     {@code -1L} when {@code hasExistingEntry} is {@code false}.
     * @param sourceModified   Last-modified timestamp of the source file.
     * @param updateMode       One of the {@code UPDATE_MODE_} constants above.
     * @return {@code true} when the item should be staged for the zip add.
     */
    public boolean shouldStageAdd(boolean hasExistingEntry, long existingTime,
                                  long sourceModified, int updateMode) {
        if (updateMode == UPDATE_MODE_SKIP_ALL) {
            return !hasExistingEntry;
        }
        if (updateMode == UPDATE_MODE_UPDATE_AND_REPLACE) {
            if (hasExistingEntry) {
                return sourceModified > existingTime;
            }
            return true;
        }
        // REPLACE_ALL -- always include.
        return true;
    }

    /**
     * Decide whether to add an item to a zip archive and mark any existing
     * entry that should be removed.
     *
     * <p>Equivalent to the decision part of
     * {@code FileOperationsHelper.shouldAdd} (original line 2203).</p>
     *
     * <p>When the decision is {@code true} the caller removes the existing
     * entry identified by {@code targetName} from the archive before writing
     * the new version.</p>
     *
     * @param hasExistingEntry {@code true} when the archive already contains
     *     an entry with the target name or a child path.
     * @param existingTime     Modification time of the existing entry, or
     *     {@code -1L} when {@code hasExistingEntry} is {@code false}.
     * @param sourceModified   Last-modified timestamp of the source file.
     * @param updateMode       One of the {@code UPDATE_MODE_} constants above.
     * @param toRemove         Caller-mutated set; the caller adds the existing
     *     entry key here when the decision is {@code true} and the caller owns
     *     the removal loop.  The set is only touched when the update mode is
     *     REPLACE_ALL or UPDATE_AND_REPLACE.
     * @return {@code true} when the item should be added to the archive.
     */
    public boolean shouldAdd(boolean hasExistingEntry, long existingTime,
                             long sourceModified, int updateMode,
                             java.util.Set<String> toRemove) {
        switch (updateMode) {
            case UPDATE_MODE_SKIP_ALL:
                return !hasExistingEntry;
            case UPDATE_MODE_UPDATE_AND_REPLACE:
                if (hasExistingEntry && sourceModified <= existingTime) {
                    return false;
                }
                if (hasExistingEntry) {
                    toRemove.add("existing");
                }
                return true;
            default:
                // REPLACE_ALL -- mark existing for removal and add.
                if (hasExistingEntry) {
                    toRemove.add("existing");
                }
                return true;
        }
    }

    /**
     * Resolve the destination file path for a conflict decision.
     *
     * <p>Equivalent to the switch body of
     * {@code FileOperationsHelper.resolveDestination} (original line 1482).</p>
     *
     * @param action         One of the {@code ACTION_} constants above.
     * @param sourceName     Name of the source file that triggered the conflict.
     * @param destinationDir Human-readable path of the destination directory.
     * @return The destination path string for the action, or {@code null} for
     *         {@link #ACTION_SKIP}.
     */
    public String resolveDestination(int action, String sourceName,
                                     String destinationDir) {
        switch (action) {
            case ACTION_SKIP:
                return null;
            case ACTION_KEEP_BOTH:
                return new StringBuilder(destinationDir)
                        .append(java.io.File.separator)
                        .append(getDuplicateName(sourceName))
                        .toString();
            case ACTION_REPLACE:
            default:
                return new StringBuilder(destinationDir)
                        .append(java.io.File.separator)
                        .append(sourceName)
                        .toString();
        }
    }

    /**
     * Generate a duplicate name for the {@link #ACTION_KEEP_BOTH} case.
     *
     * <p>Appends the first available numeric suffix to separate the file from
     * any existing entry that shares the base name.</p>
     *
     * @param sourceName Base file name (for example {@code "report.pdf"}).
     * @return A unique name such as {@code "report (1).pdf"}.
     */
    public String getDuplicateName(String sourceName) {
        int dot = sourceName.lastIndexOf('.');
        String base = (dot > 0) ? sourceName.substring(0, dot) : sourceName;
        String ext = (dot > 0) ? sourceName.substring(dot) : "";
        int counter = 1;
        while (true) {
            String candidate = base + " (" + counter + ")" + ext;
            counter++;
            // Accept the first candidate that is not the original name.
            if (!candidate.equals(sourceName)) {
                return candidate;
            }
        }
    }
}
