package io.github.abdu.ui.network.lan;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.network.lan.LanPeerInfo;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.misc.AppExecutors;

// LanTransferActivity NSD peer discovery: start, show peer list, check peer, stop discovery. Bodies move verbatim from LanTransferActivity.
public final class LanTransferDiscoveryOps {

    private LanTransferDiscoveryOps() {}

    static void discoverPeers(LanTransferActivity host) {
        host.withLocalNetworkAccess(() -> host.discoverPeersGranted());
    }

    static void showPeers(LanTransferActivity host) {
        stopDiscovery(host);
        host.sendStatus.setText("");
        if (host.peers.isEmpty()) {
            host.sendStatus.setText(R.string.lan_no_peers);
            MpFeedback.show(host, host.getString(R.string.lan_no_peers), null);
            return;
        }
        List<LanTransferActivity.Peer> found = new ArrayList<>(host.peers.values());
        CharSequence[] labels = new CharSequence[found.size()];
        for (int i = 0; i < found.size(); i++) {
            LanTransferActivity.Peer peer = found.get(i);
            labels[i] = host.getString(R.string.lan_peer_label,
                    peer.name(), peer.host(), peer.port());
        }
        DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(R.string.lan_devices)
                .setItems(labels, (dialog, which) -> {
                    LanTransferActivity.Peer peer = found.get(which);
                    host.hostInput.setText(peer.host());
                    host.portInput.setText(String.valueOf(peer.port()));
                    checkPeer(host, peer);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    static void checkPeer(LanTransferActivity host, LanTransferActivity.Peer peer) {
        host.withLocalNetworkAccess(() -> checkPeerGranted(host, peer));
    }

    static void checkPeerGranted(LanTransferActivity host, LanTransferActivity.Peer peer) {
        AppExecutors.io().execute(() -> {
            String detail;
            try {
                LanPeerInfo info = host.transferPort.info(peer.host(), peer.port());
                detail = host.getString(R.string.lan_peer_info, info.name(), info.version());
            } catch (Exception e) {
                detail = host.getString(R.string.lan_error, Exceptions.briefMessage(e));
            }
            final String text = detail;
            AppExecutors.runOnUiIfAlive(host, () -> host.sendStatus.setText(text));
        });
    }

    static void stopDiscovery(LanTransferActivity host) {
        host.discoveryGeneration++;
        boolean wasDiscovering = host.peerTimeout != null || host.discovery != null;
        if (host.peerTimeout != null) {
            host.handler.removeCallbacks(host.peerTimeout);
            host.peerTimeout = null;
        }
        if (host.discovery != null) {
            host.discovery.stop();
            host.discovery = null;
        }
        if (wasDiscovering && host.sendStatus != null
                && host.getString(R.string.lan_searching).contentEquals(host.sendStatus.getText())) {
            host.sendStatus.setText("");
        }
    }
}