package io.github.abdurazaaqmohammed.feature.files.network;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionProfile;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProfileStorePort;

/** Persists connection profiles through the encrypted backend store. */
public final class NetworkProfileStorePortAdapter implements NetworkProfileStorePort {
    private final Context appContext;

    public NetworkProfileStorePortAdapter(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public List<NetworkConnectionProfile> load() throws Exception {
        List<NetworkProfile> stored = new NetworkProfileStore(appContext).load();
        List<NetworkConnectionProfile> out = new ArrayList<>(stored.size());
        for (NetworkProfile profile : stored) out.add(NetworkProfileMapper.toDto(profile));
        return out;
    }

    @Override
    public void put(NetworkConnectionProfile profile, boolean learnedHostKey) throws Exception {
        new NetworkProfileStore(appContext).put(
                NetworkProfileMapper.toFeature(profile), learnedHostKey);
    }

    @Override
    public void remove(String protocol, String name) throws Exception {
        NetworkProfile backend = new NetworkProfile();
        backend.protocol = NetworkProfileMapper.nz(protocol);
        backend.name = NetworkProfileMapper.nz(name);
        new NetworkProfileStore(appContext).remove(backend);
    }

    @Override
    public void clear() throws Exception {
        NetworkProfileStore store = new NetworkProfileStore(appContext);
        List<NetworkProfile> stored = new ArrayList<>(store.load());
        for (NetworkProfile profile : stored) store.remove(profile);
    }

    @Override public boolean pinHostKey(NetworkConnectionProfile c) throws Exception {
        return new NetworkProfileStore(appContext).pinHostKey(NetworkProfileMapper.toFeature(c));
    }
}
