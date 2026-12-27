package io.github.abdurazaaqmohammed.domain.network.common;

/** Receives discovered network services and discovery status updates. */
public interface NetworkDiscoveryListener {
    void onFound(NetworkConnectionProfile profile);

    void onStatus(String message);
}
