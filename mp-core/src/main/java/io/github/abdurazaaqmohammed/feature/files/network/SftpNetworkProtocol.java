package io.github.abdurazaaqmohammed.feature.files.network;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteClient;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import io.github.abdurazaaqmohammed.feature.api.ResIds;


/** SFTP over SSH: {@code sftp://host[:port]} with password or private-key auth. */
final class SftpNetworkProtocol implements NetworkProtocol {

    static final String ID = "sftp";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String labelResName() {
        return "network_sftp_tab";
    }

    @Override
    public int labelRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", labelResName());
    }

    @Override
    public String addressHintResName() {
        return "network_sftp_address";
    }

    @Override
    public int addressHintRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", addressHintResName());
    }

    @Override
    public String helpResName() {
        return "network_sftp_help";
    }

    @Override
    public int helpRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", helpResName());
    }

    @Override
    public boolean supportsHostKeyPin() {
        return true;
    }

    @Override
    public void validate(NetworkProfile profile) {
        URI uri = profile.sftpUri();
        if (!"sftp".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || uri.getPort() == 0 || uri.getPort() > 65535 || uri.getPort() < -1
                || (uri.getPath() != null && !uri.getPath().isEmpty() && !uri.getPath().equals("/"))) {
            throw new IllegalArgumentException(
                    "Enter sftp://host (optional :port); no path, user or query");
        }
        validateUsername(profile.username);
        if (profile.usesPrivateKey()) {
            if (profile.privateKey == null || profile.privateKey.trim().isEmpty()) {
                throw new IllegalArgumentException("An SFTP private key is required");
            }
        } else if (profile.password == null || profile.password.isEmpty()) {
            throw new IllegalArgumentException("An SFTP password is required");
        }
        // A pinned key is trusted input: reject garbage instead of silently re-pinning.
        NetworkProfile.fingerprintOf(profile.hostKeyFingerprint);
    }

    @Override
    public RemoteClient connect(NetworkProfile profile) throws IOException {
        URI uri = profile.sftpUri();
        int port = uri.getPort() == -1 ? 22 : uri.getPort();
        String pin = profile.pinnedFingerprint();
        if (profile.usesPrivateKey()) {
            // The key contents and passphrase are parsed locally by JSch; neither is sent
            // to the server except as proof of possession through the public-key handshake.
            byte[] key = profile.privateKey.getBytes(StandardCharsets.UTF_8);
            byte[] passphrase = profile.privateKeyPassphrase == null
                    || profile.privateKeyPassphrase.isEmpty()
                    ? null : profile.privateKeyPassphrase.getBytes(StandardCharsets.UTF_8);
            return FeaturePortsHolder.get().netRemoteClientPort().sftpWithKey(
                    NetworkProfile.hostOf(uri), port, profile.username,
                    key, passphrase, profile.privateKeyName, pin);
        }
        return FeaturePortsHolder.get().netRemoteClientPort().sftp(NetworkProfile.hostOf(uri), port,
                profile.username, profile.password, pin);
    }

    @Override
    public String canonicalAddress(NetworkProfile profile) {
        URI uri = profile.sftpUri();
        try {
            // Lower-case the host and drop the default port so one server has one identity.
            return new URI("sftp", null, NetworkProfile.hostOf(uri).toLowerCase(Locale.ROOT),
                    uri.getPort() == 22 ? -1 : uri.getPort(), "/", null, null).toASCIIString();
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid SFTP URL", e);
        }
    }

    /** SFTP always authenticates with a real account; anonymous and embedded credentials are rejected. */
    private static void validateUsername(String username) {
        if (username == null || username.trim().isEmpty())
            throw new IllegalArgumentException("An SFTP username is required");
        for (int i = 0; i < username.length(); i++) {
            char c = username.charAt(i);
            if (c < 32 || c == 127 || c == ':' || c == '@' || c == '/' || c == '\\'
                    || c == '?' || c == '#') {
                throw new IllegalArgumentException("Invalid SFTP username");
            }
        }
    }
}
