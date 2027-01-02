package io.github.abdu.domain.re;

/**
 * Display text for native RE library download feedback. The composition root
 * resolves the values from the app string resources; the re layer never reads
 * resources.
 */
public record NativeReTexts(String downloadTitle, String downloadFailed) {
}
