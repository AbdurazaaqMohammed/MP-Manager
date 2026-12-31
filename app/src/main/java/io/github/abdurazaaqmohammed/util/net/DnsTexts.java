package io.github.abdurazaaqmohammed.util.net;

/**
 * Display text for DNS shortcut feedback. The composition root resolves the
 * values from the app string resources; the util layer never reads resources.
 * Format fields keep the raw pattern; use sites apply String.format.
 * Util-local by layering: util must not import domain.
 */
public record DnsTexts(String shortcutO, String pinnedUnsupported,
                       String applied, String qsPrivateDnsX,
                       String shortcutFailed) {
}
