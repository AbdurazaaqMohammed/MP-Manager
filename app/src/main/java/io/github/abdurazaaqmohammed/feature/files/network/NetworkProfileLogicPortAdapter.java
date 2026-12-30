package io.github.abdurazaaqmohammed.feature.files.network;

import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionProfile;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProfileLogicPort;

/** Runs the backend connection-profile rules behind the domain port. */
public final class NetworkProfileLogicPortAdapter implements NetworkProfileLogicPort {

    @Override
    public void validate(NetworkConnectionProfile profile) {
        NetworkProfile backend = NetworkProfileMapper.toFeature(profile);
        backend.validate();
        NetworkProfileMapper.copyBack(backend, profile);
    }

    @Override
    public String canonicalAddress(NetworkConnectionProfile profile) {
        return NetworkProfileMapper.toFeature(profile).canonicalAddress();
    }

    @Override
    public boolean sameEndpoint(NetworkConnectionProfile first, NetworkConnectionProfile second) {
        return NetworkProfileMapper.toFeature(first)
                .sameEndpoint(NetworkProfileMapper.toFeature(second));
    }

    @Override
    public String fingerprintOf(String rawFingerprint) {
        return NetworkProfile.fingerprintOf(rawFingerprint);
    }

    @Override
    public String pinnedFingerprint(NetworkConnectionProfile profile) {
        return NetworkProfileMapper.toFeature(profile).pinnedFingerprint();
    }

    @Override
    public String pinId(NetworkConnectionProfile profile) {
        return NetworkProfileMapper.toFeature(profile).pinId();
    }
}
