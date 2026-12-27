package io.github.abdurazaaqmohammed.domain.network.common;

/**
 * Pure value DTO for a saved remote-filesystem connection profile.
 * Field names and defaults mirror the stored profile contract.
 */
public final class NetworkConnectionProfile {
    public String name = "";
    public String protocol = "webdav";
    public String address = "";
    public String username = "";
    public String password = "";
    public String domain = "";
    public String authentication = "password";
    public String privateKey = "";
    public String privateKeyPassphrase = "";
    public String privateKeyName = "";
    public String hostKeyFingerprint = "";
    public String previousName;

    public NetworkConnectionProfile() {
    }

    /** Stable identifier used for sidebar pinning. */
    public String pinId() {
        return protocol + ":" + name;
    }

    /** True when this profile signs in with a private key rather than a password. */
    public boolean usesPrivateKey() {
        return "private_key".equals(authentication);
    }
}
