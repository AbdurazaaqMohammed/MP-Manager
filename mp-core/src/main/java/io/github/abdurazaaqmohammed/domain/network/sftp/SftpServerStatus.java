package io.github.abdurazaaqmohammed.domain.network.sftp;

/**
 * Snapshot of the SFTP server runtime state.
 * {@code state} is one of "stopped", "starting", "running", "stopping", or "error".
 */
public record SftpServerStatus(boolean active, String state, String lastError,
                               int activePort, String activeRoot, String activeUsername) {
}
