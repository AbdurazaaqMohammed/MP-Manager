package io.github.abdurazaaqmohammed.feature.files.network;

import android.content.Context;
import android.content.Intent;

import androidx.core.content.ContextCompat;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerConfig;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerRuntimePort;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerStatus;
import io.github.abdurazaaqmohammed.ui.files.network.SftpServerService;

/** Runs the SFTP server service behind the domain runtime port. */
public final class SftpServerRuntimePortAdapter implements SftpServerRuntimePort {
    private final Context appContext;

    public SftpServerRuntimePortAdapter(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public SftpServerStatus status() {
        return new SftpServerStatus(
                SftpServerService.isActive(),
                SftpServerService.getState(),
                SftpServerService.getLastError(),
                SftpServerService.getActivePort(),
                SftpServerService.getActiveRoot(),
                SftpServerService.getActiveUsername());
    }

    @Override
    public boolean needsSharedRootConfirmation(File root) {
        return SftpServerService.needsSharedRootConfirmation(appContext, root);
    }

    @Override
    public void markSharedRootConfirmed(File root) {
        SftpServerService.markSharedRootConfirmed(appContext, root);
    }

    @Override
    public void start(SftpServerConfig config) {
        ContextCompat.startForegroundService(appContext,
                SftpServerService.startIntent(appContext, config));
    }

    @Override
    public void stop() {
        appContext.stopService(new Intent(appContext, SftpServerService.class));
    }
}
