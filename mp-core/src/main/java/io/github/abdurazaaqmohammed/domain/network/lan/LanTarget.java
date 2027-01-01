package io.github.abdurazaaqmohammed.domain.network.lan;

/** Peer endpoint and pairing PIN for a LAN transfer. */
public record LanTarget(String host, int port, String pin) {
}
