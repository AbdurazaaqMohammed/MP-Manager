package io.github.abdu.feature.files.network;

import io.github.abdu.feature.api.FeaturePortsHolder;
import io.github.abdu.domain.network.common.RemoteClient;
import java.io.IOException;

import okhttp3.HttpUrl;
import io.github.abdu.feature.api.ResIds;

/** WebDAV over HTTP(S): a collection URL plus optional basic-auth credentials. */
final class WebDavNetworkProtocol implements NetworkProtocol {

    static final String ID = "webdav";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String labelResName() {
        return "webdav_client";
    }

    @Override
    public int labelRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", labelResName());
    }

    @Override
    public String addressHintResName() {
        return "network_webdav_address";
    }

    @Override
    public int addressHintRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", addressHintResName());
    }

    @Override
    public String helpResName() {
        return "network_webdav_help";
    }

    @Override
    public int helpRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", helpResName());
    }

    @Override
    public void validate(NetworkProfile profile) {
        HttpUrl url = HttpUrl.get(profile.address);
        if (!url.username().isEmpty() || !url.password().isEmpty()
                || url.query() != null || url.fragment() != null) {
            throw new IllegalArgumentException(
                    "Enter an HTTP(S) collection URL without credentials, query or fragment");
        }
    }

    @Override
    public RemoteClient connect(NetworkProfile profile) throws IOException {
        return FeaturePortsHolder.get().netRemoteClientPort()
                .webdav(profile.address, profile.username, profile.password);
    }

    @Override
    public String canonicalAddress(NetworkProfile profile) {
        HttpUrl url = HttpUrl.get(profile.address);
        return url.newBuilder().encodedPath(url.encodedPath().endsWith("/")
                ? url.encodedPath() : url.encodedPath() + "/").build().toString();
    }
}
