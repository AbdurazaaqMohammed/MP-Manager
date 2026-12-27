package io.github.abdurazaaqmohammed.domain.network.sftp;

/**
 * Pure value DTO of SFTP server settings. The password is used only to start
 * the server and is never persisted in settings storage.
 */
public record SftpServerSettings(int port, String username, String password, String rootPath) {
}
