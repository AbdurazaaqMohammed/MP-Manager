package io.github.abdurazaaqmohammed.domain.network.lan;

/** Receives mDNS peer discovery events. Callbacks arrive on backend discovery threads. */
public interface LanDiscoveryListener {
    void onPeer(String name, String host, int port);

    void onError(String message);
}
