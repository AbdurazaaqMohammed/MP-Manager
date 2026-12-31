package io.github.abdurazaaqmohammed.domain.crypto;

/**
 * Error text for the crypto file port adapter. The composition root resolves
 * the values from the app string resources; the feature layer never reads
 * resources. Format fields keep the raw pattern; use sites apply
 * String.format.
 */
public record CryptoFileTexts(String entryNotFound, String extractBlockedEntry) {
}
