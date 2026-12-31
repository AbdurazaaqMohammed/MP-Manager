package io.github.abdurazaaqmohammed.feature.files.network;

import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionProfile;

/** Converts between the domain profile DTO and the backend profile. */
public final class NetworkProfileMapper {

    private NetworkProfileMapper() {
    }

    static String nz(String value) {
        return value == null ? "" : value;
    }

    public static NetworkProfile toFeature(NetworkConnectionProfile dto) {
        NetworkProfile p = new NetworkProfile();
        p.name = nz(dto.name);
        p.protocol = nz(dto.protocol);
        p.address = nz(dto.address);
        p.username = nz(dto.username);
        p.password = nz(dto.password);
        p.domain = nz(dto.domain);
        p.authentication = nz(dto.authentication);
        p.privateKey = nz(dto.privateKey);
        p.privateKeyPassphrase = nz(dto.privateKeyPassphrase);
        p.privateKeyName = nz(dto.privateKeyName);
        p.hostKeyFingerprint = nz(dto.hostKeyFingerprint);
        p.previousName = dto.previousName;
        return p;
    }

    public static NetworkConnectionProfile toDto(NetworkProfile p) {
        NetworkConnectionProfile dto = new NetworkConnectionProfile();
        copyBack(p, dto);
        return dto;
    }

    static void copyBack(NetworkProfile p, NetworkConnectionProfile dto) {
        dto.name = nz(p.name);
        dto.protocol = nz(p.protocol);
        dto.address = nz(p.address);
        dto.username = nz(p.username);
        dto.password = nz(p.password);
        dto.domain = nz(p.domain);
        dto.authentication = nz(p.authentication);
        dto.privateKey = nz(p.privateKey);
        dto.privateKeyPassphrase = nz(p.privateKeyPassphrase);
        dto.privateKeyName = nz(p.privateKeyName);
        dto.hostKeyFingerprint = nz(p.hostKeyFingerprint);
        dto.previousName = p.previousName;
    }
}
