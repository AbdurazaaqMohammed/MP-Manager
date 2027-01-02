package io.github.abdu.ui.network.lan;

import java.io.File;
import java.util.concurrent.CompletableFuture;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.network.lan.LanReceiverSession;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.misc.AppExecutors;

// LanTransferActivity PIN-guarded receiver lifecycle: start, granted start, stop, stopped UI state. Bodies move verbatim from LanTransferActivity.
public final class LanTransferReceiverOps {
    private LanTransferReceiverOps() {
    }

    static void startServer(LanTransferActivity host) {
        if (host.stoppingReceiver || !LanTransferActivity.receiverShutdown.isDone()) {
            showReceiverStopped(host);
            return;
        }
        host.withLocalNetworkAccess(() -> startServerGranted(host));
    }

    static void startServerGranted(LanTransferActivity host) {
        if (host.stoppingReceiver || !LanTransferActivity.receiverShutdown.isDone()) {
            showReceiverStopped(host);
            return;
        }
        if (host.server != null || !host.serverSwitch.isChecked()) return;
        Integer port = host.parsePort();
        if (port == null) {
            host.serverSwitch.setChecked(false);
            MpFeedback.show(host, host.getString(R.string.lan_bad_port), null);
            return;
        }
        host.serverSwitch.setEnabled(false);
        host.serverStatus.setText(host.getString(R.string.lan_server_running, port));
        final String deviceName = host.transferPort.defaultDeviceName();
        LanReceiverSession created = host.transferPort.createReceiver(
                host.incomingDir.getAbsolutePath(), deviceName, host.sessionPin, port);
        created.setListener((fileName, filePath) -> AppExecutors.runOnUiIfAlive(host,
                () -> {
                    if (host.server == created && !host.stoppingReceiver) MpFeedback.show(host,
                            host.getString(R.string.lan_upload_received, fileName), null);
                }));
        // Own the resource BEFORE starting it. Destruction always closes it, even if
        // the worker has not run yet or its eventual UI callback is dropped.
        host.server = created;
        host.receiverExecutor.execute(() -> {
            Exception failure = null;
            try {
                created.start();
            } catch (Exception e) {
                failure = e;
                created.close();
            }
            final Exception error = failure;
            if (!AppExecutors.isActivityAlive(host)) {
                created.close();
                return;
            }
            AppExecutors.runOnUiIfAlive(host, () -> {
                // Stop retains ownership until its background close completes. An
                // obsolete callback must never block the UI by closing that receiver.
                if (host.server != created || host.stoppingReceiver) return;
                if (!host.permissionAccess.isGranted()) {
                    stopServer(host);
                    host.showPermissionDenied();
                    return;
                }
                host.serverSwitch.setEnabled(true);
                if (error != null) {
                    host.server = null; // The startup worker already closed this failed receiver.
                    host.serverSwitch.setChecked(false);
                    host.serverStatus.setText(host.getString(R.string.lan_server_error, Exceptions.briefMessage(error)));
                    return;
                }
                for (File file : host.sharedFiles) {
                    try {
                        created.share(file.getAbsolutePath());
                    } catch (Exception ignored) {
                    }
                }
                host.advertisement = host.networkServices.register(host,
                        deviceName, created.port());
                host.serverStatus.setText(host.getString(R.string.lan_server_running, created.port()));
                host.addressView.setText(host.getString(R.string.lan_address_label,
                        host.transferPort.localAddresses(created.port())));
            });
        });
    }

    static void stopServer(LanTransferActivity host) {
        LanTransferDiscoveryOps.stopDiscovery(host);
        if (host.advertisement != null) {
            host.advertisement.stop();
            host.advertisement = null;
        }
        if (host.server != null && !host.stoppingReceiver) {
            LanReceiverSession stopping = host.server;
            host.stoppingReceiver = true;
            // Signal even a queued startup immediately, without waiting for a commit's
            // monitor. close() remains the terminal barrier and always runs off the UI.
            stopping.requestStop();
            CompletableFuture<Void> closed = new CompletableFuture<>();
            LanTransferActivity.receiverShutdown = CompletableFuture.allOf(LanTransferActivity.receiverShutdown, closed);
            AppExecutors.io().execute(() -> {
                try {
                    stopping.close();
                } finally {
                    closed.complete(null);
                    AppExecutors.runOnUiIfAlive(host, () -> {
                        if (host.server != stopping) return;
                        host.server = null;
                        host.stoppingReceiver = false;
                        showReceiverStopped(host);
                    });
                }
            });
        }
        showReceiverStopped(host);
    }

    static void showReceiverStopped(LanTransferActivity host) {
        CompletableFuture<Void> shutdown = LanTransferActivity.receiverShutdown;
        boolean pending = host.stoppingReceiver || !shutdown.isDone();
        if (host.serverSwitch != null) host.serverSwitch.setEnabled(!pending);
        if (host.serverStatus != null) host.serverStatus.setText(pending
                ? R.string.lan_server_stopping : R.string.lan_server_stopped);
        if (host.addressView != null) {
            host.addressView.setText(host.getString(R.string.lan_address_label, "—"));
        }
        if (host.serverSwitch != null && host.serverSwitch.isChecked()) {
            host.serverSwitch.setOnCheckedChangeListener(null);
            host.serverSwitch.setChecked(false);
            host.serverSwitch.setOnCheckedChangeListener((button, checked) -> {
                if (checked) startServer(host);
                else stopServer(host);
            });
        }
        if (pending && host.watchedShutdown != shutdown) {
            host.watchedShutdown = shutdown;
            shutdown.thenRun(() -> AppExecutors.runOnUiIfAlive(host, () -> {
                if (host.server == null || host.stoppingReceiver) showReceiverStopped(host);
            }));
        }
    }
}