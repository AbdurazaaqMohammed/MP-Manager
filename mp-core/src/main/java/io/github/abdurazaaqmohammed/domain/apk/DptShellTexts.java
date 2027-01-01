package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Error text for the DPT shell protector. The composition root resolves the
 * values from the app string resources; the feature layer never reads
 * resources. Format fields keep the raw pattern; use sites apply
 * String.format.
 */
public record DptShellTexts(String outputExists, String packMissing) {
}
