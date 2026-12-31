package io.github.abdurazaaqmohammed.domain.plugins;

/**
 * Display text for the tool-pack download dialogs and feedback. The
 * composition root resolves the values from the app string resources; the
 * plugins layer never reads resources. Format fields keep the raw pattern;
 * use sites apply String.format.
 */
public record PackDownloadTexts(String packsNothingMissing, String packsItemMupdf,
                                String packsItemAapt2, String packsItemCodec,
                                String packsSectionTools, String packsSectionLanguages,
                                String packsSelectTitle, String packsDownloadSelected,
                                String packsNoneSelected, String packsDownloadingAll,
                                String packsDownloadCancelled, String packsDownloadFinished,
                                String packsSettingsTitle, String packsDownloadFinishedFailed) {
}
