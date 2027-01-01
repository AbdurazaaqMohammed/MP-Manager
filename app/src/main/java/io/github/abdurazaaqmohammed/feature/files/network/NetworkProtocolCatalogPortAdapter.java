package io.github.abdurazaaqmohammed.feature.files.network;

import android.content.Context;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.network.common.NetworkProtocolCatalogPort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProtocolInfo;
import io.github.abdurazaaqmohammed.feature.api.ResIds;

/** Exposes the protocol registry behind the domain catalog port. */
public final class NetworkProtocolCatalogPortAdapter implements NetworkProtocolCatalogPort {
    private final Context appContext;

    public NetworkProtocolCatalogPortAdapter(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public List<String> ids() {
        return NetworkProtocolRegistry.ids();
    }

    @Override
    public NetworkProtocolInfo info(String protocolId) {
        NetworkProtocol protocol = NetworkProtocolRegistry.get(protocolId);
        if (protocol == null) return null;
        String label = protocol.labelRes() == 0 ? "" : appContext.getString(protocol.labelRes());
        int hintRes = protocol.addressHintRes();
        String addressHint = hintRes == 0
                ? ResIds.string(appContext, "network_webdav_address") : appContext.getString(hintRes);
        int helpRes = protocol.helpRes();
        String help = helpRes == 0
                ? ResIds.string(appContext, "network_webdav_help") : appContext.getString(helpRes);
        return new NetworkProtocolInfo(protocol.id(), label, addressHint, help,
                protocol.supportsHostKeyPin());
    }
}
