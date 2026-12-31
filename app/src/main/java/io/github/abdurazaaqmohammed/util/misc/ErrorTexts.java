package io.github.abdurazaaqmohammed.util.misc;

/**
 * Display text for error dialogs and feedback. The composition root resolves
 * the values from the app string resources; the util layer never reads
 * resources. Util-local by layering: util must not import domain.
 */
public record ErrorTexts(String errTitlePermission, String errSummaryPermission,
                         String errTitleNoSpace, String errSummaryNoSpace,
                         String errTitleNotFound, String errSummaryNotFound,
                         String errTitlePathIssue, String errSummaryPathIssue,
                         String errTitleArchiveFormat, String errSummaryArchiveFormat,
                         String errTitleNetwork, String errSummaryNetwork,
                         String errTitleMemory, String errSummaryMemory,
                         String errTitleNoApp, String errSummaryNoApp,
                         String errTitleCancelled, String errSummaryCancelled,
                         String errTitleGeneric, String errSummaryGeneric,
                         String failed, String copied, String error, String copyLog) {
}
