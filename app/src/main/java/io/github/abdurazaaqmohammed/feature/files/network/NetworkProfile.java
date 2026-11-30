package io.github.abdurazaaqmohammed.feature.files.network;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import okhttp3.HttpUrl;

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
    transient String previousName;

    public String pinId() { return protocol + ":" + name; }
    public String storageIdentity() { return canonicalAddress() + "\u0000" + username + "\u0000" + domain; }

    /** True when this profile authenticates with a private key rather than a password. */
    public boolean usesPrivateKey() { return "private_key".equals(authentication); }

    public void validate() {
        if (protocol.equals("webdav")) {
            HttpUrl url = HttpUrl.get(address);
            if (!url.username().isEmpty() || !url.password().isEmpty() || url.query() != null || url.fragment() != null)
                throw new IllegalArgumentException("Enter an HTTP(S) collection URL without credentials, query or fragment");
        } else if (protocol.equals("smb")) {
            URI uri = smbUri();
            RemotePath.validateName(share());
            if (!"smb".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getQuery() != null || uri.getFragment() != null || uri.getPort() == 0
                    || uri.getPort() > 65535 || uri.getPort() < -1)
                throw new IllegalArgumentException("Enter smb://host/share (optional :port)");
        } else if (protocol.equals("sftp")) {
            URI uri = sftpUri();
            if (!"sftp".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || uri.getPort() == 0 || uri.getPort() > 65535 || uri.getPort() < -1
                    || (uri.getPath() != null && !uri.getPath().isEmpty() && !uri.getPath().equals("/")))
                throw new IllegalArgumentException("Enter sftp://host (optional :port); no path, user or query");
            validateSftpUsername(username);
            if (usesPrivateKey()) {
                if (privateKey == null || privateKey.trim().isEmpty())
                    throw new IllegalArgumentException("An SFTP private key is required");
            } else {
                if (password == null || password.isEmpty())
                    throw new IllegalArgumentException("An SFTP password is required");
            }
            // A pinned key is trusted input: reject garbage instead of silently re-pinning.
            fingerprintOf(hostKeyFingerprint);
        } else throw new IllegalArgumentException("Unknown network protocol");
        if (name.trim().isEmpty()) name = address;
    }

    /** SFTP always authenticates with a real account; anonymous and embedded credentials are rejected. */
    private static void validateSftpUsername(String username) {
        if (username == null || username.trim().isEmpty())
            throw new IllegalArgumentException("An SFTP username is required");
        for (int i = 0; i < username.length(); i++) {
            char c = username.charAt(i);
            if (c < 32 || c == 127 || c == ':' || c == '@' || c == '/' || c == '\\' || c == '?' || c == '#')
                throw new IllegalArgumentException("Invalid SFTP username");
        }
    }

    private URI smbUri() {
        try { return new URI(address); }
        catch (Exception e) { throw new IllegalArgumentException("Invalid SMB URL", e); }
    }

    public String share() {
        String path = smbUri().getPath();
        if (path == null || !path.startsWith("/")) throw new IllegalArgumentException("An SMB share is required");
        String share = path.substring(1);
        if (share.endsWith("/")) share = share.substring(0, share.length() - 1);
        return share;
    }

    private URI sftpUri() {
        try { return new URI(address); }
        catch (Exception e) { throw new IllegalArgumentException("Invalid SFTP URL", e); }
    }

    /** IPv6 literals come back bracketed from URI; JSch wants the bare address. */
    private static String hostOf(URI uri) {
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
    static String fingerprintOf(String raw) {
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
        if (protocol.equals("webdav")) return new WebDavClient(address, username, password);
        if (protocol.equals("sftp")) {
            URI uri = sftpUri();
            int port = uri.getPort() == -1 ? 22 : uri.getPort();
            String pin = pinnedFingerprint();
            if (usesPrivateKey()) {
                // The key contents and passphrase are parsed locally by JSch; neither is sent
                // to the server except as proof of possession through the public-key handshake.
                byte[] key = privateKey.getBytes(StandardCharsets.UTF_8);
                byte[] passphrase = privateKeyPassphrase == null || privateKeyPassphrase.isEmpty()
                        ? null : privateKeyPassphrase.getBytes(StandardCharsets.UTF_8);
                return new SftpClient(hostOf(uri), port, username, key, passphrase, privateKeyName, pin);
            }
            return new SftpClient(hostOf(uri), port, username, password, pin);
        }
        URI uri = smbUri();
        String host = uri.getHost();
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        return new SmbClient(host, uri.getPort() == -1 ? 445 : uri.getPort(), share(), username, password, domain);
    }

    public String canonicalAddress() {
        validate();
        if (protocol.equals("webdav")) {
            HttpUrl url = HttpUrl.get(address);
            return url.newBuilder().encodedPath(url.encodedPath().endsWith("/")
                    ? url.encodedPath() : url.encodedPath() + "/").build().toString();
        }
        if (protocol.equals("sftp")) {
            URI uri = sftpUri();
            try {
                // Lower-case the host and drop the default port so one server has one identity.
                return new URI("sftp", null, hostOf(uri).toLowerCase(Locale.ROOT),
                        uri.getPort() == 22 ? -1 : uri.getPort(), "/", null, null).toASCIIString();
            } catch (URISyntaxException e) { throw new IllegalArgumentException("Invalid SFTP URL", e); }
        }
        URI uri = smbUri();
        try {
            return new URI("smb", null, uri.getHost().toLowerCase(Locale.ROOT),
                    uri.getPort() == 445 ? -1 : uri.getPort(), "/" + share() + "/", null, null).toASCIIString();
        } catch (URISyntaxException e) { throw new IllegalArgumentException("Invalid SMB URL", e); }
    }
}
