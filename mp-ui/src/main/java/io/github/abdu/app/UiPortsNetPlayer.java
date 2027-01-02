package io.github.abdu.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsNetPlayer {
    private UiPortsNetPlayer() {}
    public static io.github.abdu.domain.network.common.NetworkProfileStorePort netProfileStorePort() { return ServiceBridge.services().netProfileStorePort(); }
    public static io.github.abdu.domain.network.lan.LanTransferPort netLanTransferPort() { return ServiceBridge.services().netLanTransferPort(); }
    public static io.github.abdu.domain.network.sftp.SftpServerPort netSftpServerPort() { return ServiceBridge.services().netSftpServerPort(); }
    public static io.github.abdu.domain.network.common.NetworkConnectionPort netNetworkConnectionPort() { return ServiceBridge.services().netNetworkConnectionPort(); }
    public static io.github.abdu.domain.network.common.FtpProfilePort netFtpProfilePort() { return ServiceBridge.services().netFtpProfilePort(); }
    public static io.github.abdu.domain.network.http.HttpFileServerPort netHttpFileServerPort() { return ServiceBridge.services().netHttpFileServerPort(); }
    public static io.github.abdu.domain.player.media.PlayerSessionPort playerSession() { return ServiceBridge.services().playerSession(); }
}
