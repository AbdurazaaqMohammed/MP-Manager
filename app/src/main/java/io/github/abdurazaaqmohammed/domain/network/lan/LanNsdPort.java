package io.github.abdurazaaqmohammed.domain.network.lan;

/** mDNS advertisement and peer discovery for LAN transfer. */
public interface LanNsdPort {

    /** Advertises this device while the receive server runs. */
    LanNsdRegistration register(String deviceName, int port);

    /** Discovers LAN peers and reports through the listener. */
    LanNsdRegistration discover(LanDiscoveryListener listener);
}
