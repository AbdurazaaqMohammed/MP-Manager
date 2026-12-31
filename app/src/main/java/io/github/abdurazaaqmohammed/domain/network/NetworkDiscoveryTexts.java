package io.github.abdurazaaqmohammed.domain.network;

/**
 * Status text for LAN network discovery. The composition root resolves the
 * values from the app string resources; the feature layer never reads
 * resources.
 */
public record NetworkDiscoveryTexts(String discoveryUnavailable, String discoveryNoLan,
                                    String discoveryScanning, String discoveryFinished) {
}
