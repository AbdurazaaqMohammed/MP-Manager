package io.github.abdurazaaqmohammed.domain.network.common;

/**
 * Display metadata for one registered network protocol.
 * {@code help} and {@code addressHint} are localized and already apply
 * the default WebDAV fallback text when a protocol supplies none.
 */
public record NetworkProtocolInfo(String id, String label, String addressHint,
                                  String help, boolean supportsHostKeyPin) {
}
