package io.github.abdurazaaqmohammed.domain.re;

/**
 * Display text for the dex dialog API. The composition root resolves the
 * values from the app string resources; the re layer never reads resources.
 * Format fields keep the raw pattern; use sites apply String.format.
 */
public record DexDialogTexts(String invertSelection, String foMultidex,
                              String find, String replaceWith, String matchCase,
                              String replace, String foEnterFind,
                              String dexDecryptStrings, String loading,
                              String dexAntiConfuseNoop, String apply,
                              String foReplacementsApply, String saving,
                              String foReplaced, String cancelled,
                              String dexNoStringsDecrypted, String dexDecryptedN) {
}
