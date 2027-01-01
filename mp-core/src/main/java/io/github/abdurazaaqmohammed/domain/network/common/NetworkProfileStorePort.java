package io.github.abdurazaaqmohammed.domain.network.common;

import java.util.List;

/** Encrypted persistence for saved connection profiles. */
public interface NetworkProfileStorePort {

    /** Loads the stored profiles. Throws Exception on corrupt data. */
    List<NetworkConnectionProfile> load() throws Exception;

    /** Stores one profile. A rename updates the sidebar pin id. */
    void put(NetworkConnectionProfile profile, boolean learnedHostKey) throws Exception;

    /** Removes the profile that matches the protocol and name. */
    void remove(String protocol, String name) throws Exception;

    /** Removes every stored profile. */
    void clear() throws Exception;

    /** Pins the learned host key on the stored profile with the same identity. */
    boolean pinHostKey(NetworkConnectionProfile connected) throws Exception;
}
