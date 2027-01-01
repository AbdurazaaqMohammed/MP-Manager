package io.github.abdurazaaqmohammed.feature.files.network;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionProfile;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkDiscoveryListener;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkDiscoveryPort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkDiscoverySession;

/** Opens SMB-tab discovery sessions behind the domain port. */
public final class NetworkDiscoveryPortAdapter implements NetworkDiscoveryPort {
    private final Context appContext;

    public NetworkDiscoveryPortAdapter(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public NetworkDiscoverySession open(NetworkDiscoveryListener listener) {
        NetworkDiscovery session = new NetworkDiscovery(appContext, new NetworkDiscovery.Listener() {
            @Override public void found(NetworkProfile profile) {
                if (listener != null) listener.onFound(NetworkProfileMapper.toDto(profile));
            }

            @Override public void status(String message) {
                if (listener != null) listener.onStatus(message);
            }
        });
        return new SessionHandle(session);
    }

    @Override
    public String endpointKey(NetworkConnectionProfile profile) {
        return NetworkDiscovery.endpointKey(NetworkProfileMapper.toFeature(profile));
    }

    private static final class SessionHandle implements NetworkDiscoverySession {
        private final NetworkDiscovery session;

        SessionHandle(NetworkDiscovery session) {
            this.session = session;
        }

        @Override public void start() { session.start(); }
        @Override public void scanSmb() { session.scanSmb(); }
        @Override public void close() { session.close(); }
    }
}
