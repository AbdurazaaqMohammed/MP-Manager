package io.github.abdurazaaqmohammed.feature.files.network;

import android.content.Context;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProtocolCatalogPort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProtocolInfo;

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
        String addressHint = appContext.getString(hintRes == 0
                ? R.string.network_webdav_address : hintRes);
        int helpRes = protocol.helpRes();
        String help = appContext.getString(helpRes == 0 ? R.string.network_webdav_help : helpRes);
        return new NetworkProtocolInfo(protocol.id(), label, addressHint, help,
                protocol.supportsHostKeyPin());
    }
}
