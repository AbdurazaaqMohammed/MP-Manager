package io.github.abdurazaaqmohammed.domain.files;

/**
 * Log and skip-reason text for the file organizer executor. The composition
 * root resolves the values from the app string resources; the feature layer
 * never reads resources. Format fields keep the raw pattern; use sites apply
 * String.format.
 */
public record OrganizerTexts(String logFail, String skipExists, String skipNameClash,
                             String skipConflictLimit, String logConflictLimit,
                             String logTrash, String logDelete, String logSame,
                             String logSkip, String logMove, String logCopy,
                             String logRename) {
}
