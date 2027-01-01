package io.github.abdurazaaqmohammed.domain.network.http;

/** Pure value DTO of user-configurable HTTP file server settings. */
public record HttpServerSettings(int port, String pin, String rootPath, boolean writable) {
}
