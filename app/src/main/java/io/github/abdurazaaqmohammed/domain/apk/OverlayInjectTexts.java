package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Log text for overlay resource injection. The composition root resolves the
 * values from the app string resources; the feature layer never reads
 * resources. Format fields keep the raw pattern; use sites apply
 * String.format.
 */
public record OverlayInjectTexts(String embeddingFonts, String embeddingVideo,
                                 String embeddingAudio, String injectedOverlay,
                                 String savedTo) {
}
