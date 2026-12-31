package io.github.abdurazaaqmohammed.domain.network;

/**
 * Default profile names for FTP. The composition root resolves the values
 * from the app string resources; the feature layer never reads resources.
 */
public record FtpProfileTexts(String defaultServer, String defaultClient) {
}
