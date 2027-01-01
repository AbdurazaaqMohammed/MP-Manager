package io.github.abdurazaaqmohammed.domain.apk.optimize;

/**
 * Log text for the anti-split merge flow. The composition root resolves the
 * values from the app string resources; the data impl never reads resources.
 */
public record ApkOptMergeTexts(String cannotCreateTmp, String skipEntryFormat,
                               String extractNativeLibsFormat, String writingApk) {
}