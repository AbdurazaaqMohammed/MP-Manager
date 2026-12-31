package io.github.abdurazaaqmohammed.domain.re;

/**
 * Log text for the fast dex patch engine. The composition root resolves the
 * values from the app string resources; the re layer never reads resources.
 * Format fields keep the raw pattern; use sites apply String.format.
 */
public record FastDexPatchTexts(String disassembled, String assembling) {
}
