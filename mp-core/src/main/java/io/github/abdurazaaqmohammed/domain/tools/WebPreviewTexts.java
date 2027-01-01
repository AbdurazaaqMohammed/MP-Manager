package io.github.abdurazaaqmohammed.domain.tools;

/**
 * Warning text for the web preview eligibility check. The composition root
 * resolves the values from the app string resources; the feature layer never
 * reads resources. Format fields keep the raw pattern; use sites apply
 * String.format.
 */
public record WebPreviewTexts(String wpOpenIncompleteWarning) {
}
