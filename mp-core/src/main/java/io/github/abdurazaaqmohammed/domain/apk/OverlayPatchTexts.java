package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Log text for the overlay patch runner. The composition root resolves the
 * values from the app string resources; the feature layer never reads
 * resources. Format fields keep the raw pattern; use sites apply
 * String.format.
 */
public record OverlayPatchTexts(String generated, String skippedPatched,
                                String skippedAbstract, String noOncreate,
                                String injectedOverlay, String targetDex) {
}
