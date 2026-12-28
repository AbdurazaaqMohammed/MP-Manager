package io.github.abdurazaaqmohammed.domain.network.common;

/** Handle to one running network discovery session. */
public interface NetworkDiscoverySession {
    void start();

    void scanSmb();

    void close();
}
