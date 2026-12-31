package io.github.abdurazaaqmohammed.domain.network.common;

/**
 * Display text for network endpoint validation. The composition root
 * resolves the values from the app string resources; the data impl never
 * reads resources.
 */
public record NetworkConnectionTexts(String invalidPort, String invalidHost,
                                     java.util.List<String> ftpSecurityOptions) {
}