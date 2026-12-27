package io.github.abdurazaaqmohammed.domain.network.lan;

/** One locally shared file entry exposed by a running LAN receiver. */
public record LanSharedFile(String token, String path, String name) {
}
