package io.github.abdurazaaqmohammed.domain.plugins;

/**
 * Display text for the tool-pack download prompt. The composition root
 * resolves the values from the app string resources; the plugins layer
 * never reads resources. Format fields keep the raw pattern; use sites
 * apply String.format.
 */
public record PackPromptTexts(String toolsHubMinSdk) {
}
