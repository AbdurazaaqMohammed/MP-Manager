package io.github.abdurazaaqmohammed.feature.files.network;

import io.github.abdurazaaqmohammed.domain.network.common.RemoteClient;
import io.github.abdurazaaqmohammed.domain.network.common.RemotePath;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.feature.api.ResIds;


/** SMB2/3 share: {@code smb://host/share} with optional port and domain. */
final class SmbNetworkProtocol implements NetworkProtocol {

    static final String ID = "smb";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String labelResName() {
        return "network_smb_tab";
    }

    @Override
    public int labelRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", labelResName());
    }

    @Override
    public String addressHintResName() {
        return "network_smb_address";
    }

    @Override
    public int addressHintRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", addressHintResName());
    }

    @Override
    public String helpResName() {
        return "network_smb_help";
    }

    @Override
    public int helpRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", helpResName());
    }

    @Override
    public void validate(NetworkProfile profile) {
        URI uri = profile.smbUri();
        RemotePath.validateName(profile.share());
        if (!"smb".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || uri.getPort() == 0 || uri.getPort() > 65535 || uri.getPort() < -1) {
            throw new IllegalArgumentException("Enter smb://host/share (optional :port)");
        }
    }

    @Override
    public RemoteClient connect(NetworkProfile profile) throws IOException {
        URI uri = profile.smbUri();
        return new SmbClient(NetworkProfile.hostOf(uri),
                uri.getPort() == -1 ? 445 : uri.getPort(), profile.share(),
                profile.username, profile.password, profile.domain);
    }

    @Override
    public String canonicalAddress(NetworkProfile profile) {
        URI uri = profile.smbUri();
        try {
            return new URI("smb", null, uri.getHost().toLowerCase(Locale.ROOT),
                    uri.getPort() == 445 ? -1 : uri.getPort(),
                    "/" + profile.share() + "/", null, null).toASCIIString();
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid SMB URL", e);
        }
    }
}
