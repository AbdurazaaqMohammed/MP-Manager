package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsNetPlayer {
    private UiPortsNetPlayer() {}
    public static io.github.abdurazaaqmohammed.domain.network.common.NetworkProfileStorePort netProfileStorePort() { return ServiceLocator.get().netProfileStorePort(); }
    public static io.github.abdurazaaqmohammed.domain.network.lan.LanTransferPort netLanTransferPort() { return ServiceLocator.get().netLanTransferPort(); }
    public static io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerPort netSftpServerPort() { return ServiceLocator.get().netSftpServerPort(); }
    public static io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionPort netNetworkConnectionPort() { return ServiceLocator.get().netNetworkConnectionPort(); }
    public static io.github.abdurazaaqmohammed.domain.network.common.FtpProfilePort netFtpProfilePort() { return ServiceLocator.get().netFtpProfilePort(); }
    public static io.github.abdurazaaqmohammed.domain.network.http.HttpFileServerPort netHttpFileServerPort() { return ServiceLocator.get().netHttpFileServerPort(); }
    public static io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionPort playerSession() { return ServiceLocator.get().playerSession(); }
}
