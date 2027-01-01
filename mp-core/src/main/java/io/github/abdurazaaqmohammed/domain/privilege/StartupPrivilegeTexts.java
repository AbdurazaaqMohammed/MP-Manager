package io.github.abdurazaaqmohammed.domain.privilege;

/**
 * Display text for startup privilege feedback. The composition root resolves
 * the values from the app string resources; the privilege layer never reads
 * resources.
 */
public record StartupPrivilegeTexts(String rootDetectedEnabled) {
}