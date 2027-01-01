package io.github.abdurazaaqmohammed.domain.network.common;

/** Factory for SMB-tab discovery sessions. */
public interface NetworkDiscoveryPort {

    /** Opens a discovery session and reports through the listener. */
    NetworkDiscoverySession open(NetworkDiscoveryListener listener);

    /** Returns the stable endpoint key of the profile. */
    String endpointKey(NetworkConnectionProfile profile);
}
