package io.github.abdu.domain.network.lan;

/** Peer endpoint and pairing PIN for a LAN transfer. */
public record LanTarget(String host, int port, String pin) {
}
