package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * Format strings for the toast tool log text. The composition root resolves
 * the values from the app string resources; the data impl never reads them.
 */
public record ToastToolTexts(String patchingFormat, String savedToFormat,
                             String injectedToastFormat, String removedToastFormat,
                             String modifiedDexFormat, String targetDexFormat) {
}