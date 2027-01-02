package io.github.abdu.domain.network.lan;

/** Remote share listing entry offered by a LAN peer. */
public record LanShare(String token, String name, long size) {
}
