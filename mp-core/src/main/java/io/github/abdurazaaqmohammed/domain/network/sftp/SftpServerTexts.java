package io.github.abdurazaaqmohammed.domain.network.sftp;

/**
 * Display text for the SFTP server port. The composition root resolves the
 * values from the app string resources; the data impl never reads resources.
 */
public record SftpServerTexts(String portInvalid, String usernameInvalid,
                              String passwordInvalid, String shareAllMessage,
                              String rootInvalid) {
}