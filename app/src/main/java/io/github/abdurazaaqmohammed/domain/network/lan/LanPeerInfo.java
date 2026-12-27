package io.github.abdurazaaqmohammed.domain.network.lan;

/** Peer device name and protocol version reported by a LAN receiver. */
public record LanPeerInfo(String name, int version) {
}
