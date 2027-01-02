package io.github.abdu.domain.network.lan;

/** Result of a completed LAN upload. */
public record LanUploadResult(String name, long bytes) {
}
