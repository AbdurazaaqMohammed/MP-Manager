package io.github.abdurazaaqmohammed.domain.network.http;

/**
 * Snapshot of the HTTP file server runtime state.
 * {@code state} is one of "stopped", "starting", "running", "stopping", or "error".
 */
public record HttpServerStatus(boolean active, String state, String lastError,
                               int activePort, String activeRoot, boolean writable) {
}
