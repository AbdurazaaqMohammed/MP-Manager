package io.github.abdurazaaqmohammed.feature.lan;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.network.lan.LanDiscoveryListener;
import io.github.abdurazaaqmohammed.domain.network.lan.LanNsdPort;
import io.github.abdurazaaqmohammed.domain.network.lan.LanNsdRegistration;

/** Registers LAN mDNS services behind the domain port. */
public final class LanNsdPortAdapter implements LanNsdPort {
    private final Context appContext;

    public LanNsdPortAdapter(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public LanNsdRegistration register(String deviceName, int port) {
        LanTransferNsd.Registration registration =
                LanTransferNsd.register(appContext, deviceName, port);
        return registration::stop;
    }

    @Override
    public LanNsdRegistration discover(LanDiscoveryListener listener) {
        LanTransferNsd.Registration registration = LanTransferNsd.discover(
                appContext, new LanTransferNsd.DiscoveryListener() {
                    @Override public void onPeer(String name, String host, int port) {
                        if (listener != null) listener.onPeer(name, host, port);
                    }

                    @Override public void onError(String message) {
                        if (listener != null) listener.onError(message);
                    }
                });
        return registration::stop;
    }
}
