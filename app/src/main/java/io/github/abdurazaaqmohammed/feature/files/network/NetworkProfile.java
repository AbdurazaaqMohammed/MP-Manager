package io.github.abdurazaaqmohammed.feature.files.network;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;

public final class NetworkProfile {
    public String name = "";
    public String protocol = "webdav";
    public String address = "";
    public String username = "";
    public String password = "";
    public String domain = "";
    /** SFTP authentication: "password" (the legacy default) or "private_key" (key only). */
    public String authentication = "password";
    /** PEM contents of the SFTP private key; used only when {@link #usesPrivateKey()} is true. */
    public String privateKey = "";
    /** Passphrase that deciphers an encrypted {@link #privateKey}; empty means none. */
    public String privateKeyPassphrase = "";
    /** Short display label for the private key (never sent to the server). */
    public String privateKeyName = "";
    /** Pinned SSH host key for SFTP, in OpenSSH form (for example {@code SHA256:...}); empty until first use. */
    public String hostKeyFingerprint = "";
    transient public String previousName;

    public String pinId() { return protocol + ":" + name; }
    public String storageIdentity() { return canonicalAddress() + "\u0000" + username + "\u0000" + domain; }

    /** True when this profile authenticates with a private key rather than a password. */
    public boolean usesPrivateKey() { return "private_key".equals(authentication); }

    public void validate() {
        NetworkProtocolRegistry.require(protocol).validate(this);
        if (name.trim().isEmpty()) name = address;
    }

    URI smbUri() {
        try { return new URI(address); }
        catch (Exception e) { throw new IllegalArgumentException("Invalid SMB URL", e); }
    }

    /** SMB share name parsed from the profile address. */
    String share() {
        String path = smbUri().getPath();
        if (path == null || !path.startsWith("/"))
            throw new IllegalArgumentException("An SMB share is required");
        String share = path.substring(1);
        if (share.endsWith("/")) share = share.substring(0, share.length() - 1);
        return share;
    }

    URI sftpUri() {
        try { return new URI(address); }
        catch (Exception e) { throw new IllegalArgumentException("Invalid SFTP URL", e); }
    }

    /** IPv6 literals come back bracketed from URI; JSch wants the bare address. */
    static String hostOf(URI uri) {
        String host = uri.getHost();
        if (host.startsWith("[") && host.endsWith("]")) return host.substring(1, host.length() - 1);
        return host;
    }

    /** Normalized pinned fingerprint, or empty when this profile has never connected. */
    public String pinnedFingerprint() {
        return hostKeyFingerprint == null ? "" : fingerprintOf(hostKeyFingerprint);
    }

    /**
     * Accepts the OpenSSH {@code SHA256:base64} (padding optional) and the legacy
     * {@code MD5:aa:bb:...} forms, returning an unpadded SHA-256 or lowercase MD5 value.
     */
    public static String fingerprintOf(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return "";
        if (value.startsWith("SHA256:")) {
            String body = value.substring("SHA256:".length());
            if (!body.matches("[A-Za-z0-9+/]{43}=?"))
                throw new IllegalArgumentException("Invalid pinned SFTP host key fingerprint");
            byte[] digest = java.util.Base64.getDecoder().decode(body);
            String canonical = java.util.Base64.getEncoder().withoutPadding().encodeToString(digest);
            if (digest.length != 32 || (!body.equals(canonical) && !body.equals(canonical + "=")))
                throw new IllegalArgumentException("Invalid pinned SFTP host key fingerprint");
            return "SHA256:" + canonical;
        }
        if (value.startsWith("MD5:")) {
            String body = value.substring("MD5:".length()).toLowerCase(Locale.ROOT);
            if (!body.matches("([0-9a-f]{2}:){15}[0-9a-f]{2}"))
                throw new IllegalArgumentException("Invalid pinned SFTP host key fingerprint");
            return "MD5:" + body;
        }
        throw new IllegalArgumentException("Invalid pinned SFTP host key fingerprint");
    }

    /** Same server, same account: the values that make a pinned key meaningful. */
    public boolean sameEndpoint(NetworkProfile other) {
        return other != null && protocol.equals(other.protocol) && username.equals(other.username)
                && canonicalAddress().equals(other.canonicalAddress());
    }

    public RemoteClient connect() throws IOException {
        validate();
        return NetworkProtocolRegistry.require(protocol).connect(this);
    }

    public String canonicalAddress() {
        validate();
        return NetworkProtocolRegistry.require(protocol).canonicalAddress(this);
    }
}
