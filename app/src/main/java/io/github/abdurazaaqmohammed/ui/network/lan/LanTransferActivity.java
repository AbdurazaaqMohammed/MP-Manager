package io.github.abdurazaaqmohammed.ui.network.lan;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.lan.LanTransferClient;
import io.github.abdurazaaqmohammed.feature.lan.LanTransferNsd;
import io.github.abdurazaaqmohammed.feature.lan.LanTransferPermission;
import io.github.abdurazaaqmohammed.feature.lan.LanTransferProtocol;
import io.github.abdurazaaqmohammed.feature.lan.LanTransferServer;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Peer-to-peer LAN transfer screen: runs a PIN-guarded receiver, advertises it
 * over NSD, and sends files or text to another MP Manager instance. The
 * receiver stops when this screen closes. A publication already in progress
 * may finish on a worker before shutdown completes.
 */
public class LanTransferActivity extends BaseActivity {
    // Shared across screen recreation: no receiver can restart until all previous
    // close() calls have returned, including an admitted exclusive-copy publication.
    private static volatile CompletableFuture<Void> receiverShutdown = CompletableFuture.completedFuture(null);

    private record Peer(String name, String host, int port) {
    }

    private record Target(String host, int port, String pin) {
    }

    private final SecureRandom random = new SecureRandom();
    private final Handler handler = AppExecutors.mainHandler();
    private final List<File> sharedFiles = new ArrayList<>();
    private final Map<String, Peer> peers = new LinkedHashMap<>();
    private final LanTransferClient client = new LanTransferClient();

    // Public seams let instrumentation control real screen transitions
    // without system permission dialogs, real mDNS, or racing the shared IO executor.
    public interface PermissionAccess {
        boolean isGranted();
        void request();
    }

    public interface NetworkServices {
        LanTransferNsd.Registration register(Context context, String name, int port);
        LanTransferNsd.Registration discover(Context context, LanTransferNsd.DiscoveryListener listener);
    }

    public interface ReceiverFactory {
        LanTransferServer create(File directory, String name, String pin, int port);
    }

    public PermissionAccess permissionAccess = new PermissionAccess() {
        @Override public boolean isGranted() {
            return LanTransferPermission.hasAccess(Build.VERSION.SDK_INT,
                    getApplicationInfo().targetSdkVersion,
                    checkSelfPermission(LanTransferPermission.NAME) == PackageManager.PERMISSION_GRANTED);
        }

        @Override public void request() {
            networkPermission.launch(LanTransferPermission.NAME);
        }
    };

    public NetworkServices networkServices = new NetworkServices() {
        @Override public LanTransferNsd.Registration register(Context context, String name, int port) {
            return LanTransferNsd.register(context, name, port);
        }

        @Override public LanTransferNsd.Registration discover(Context context,
                LanTransferNsd.DiscoveryListener listener) {
            return LanTransferNsd.discover(context, listener);
        }
    };
    public Executor receiverExecutor = AppExecutors.io();
    public ReceiverFactory receiverFactory = LanTransferServer::new;
    public long discoveryWindowMillis = 3_000;

    private MaterialSwitch serverSwitch;
    private TextView serverStatus;
    private TextView pinView;
    private TextView addressView;
    private TextView incomingView;
    private TextView sendStatus;
    private LinearLayout sharesContainer;
    private TextInputEditText hostInput;
    private TextInputEditText portInput;
    private TextInputEditText pinInput;
    private ProgressBar progress;

    private LanTransferServer server;
    private boolean stoppingReceiver;
    private CompletableFuture<Void> watchedShutdown;
    private LanTransferNsd.Registration advertisement;
    private LanTransferNsd.Registration discovery;
    private String sessionPin;
    private File incomingDir;
    private File downloadsDir;
    private Runnable pendingNetworkAction;
    private Runnable peerTimeout;
    private int discoveryGeneration;

    private final ActivityResultLauncher<String> networkPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), this::onLocalNetworkPermissionResult);

    private final ActivityResultLauncher<String[]> sharePicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) addShare(uri);
            });

    private final ActivityResultLauncher<String[]> sendPicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) sendFile(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lan_transfer);

        MaterialToolbar toolbar = findViewById(R.id.lanToolbar);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());

        serverSwitch = findViewById(R.id.lanServerSwitch);
        serverStatus = findViewById(R.id.lanServerStatus);
        pinView = findViewById(R.id.lanPin);
        addressView = findViewById(R.id.lanAddress);
        incomingView = findViewById(R.id.lanIncoming);
        sendStatus = findViewById(R.id.lanSendStatus);
        sharesContainer = findViewById(R.id.lanSharesContainer);
        hostInput = findViewById(R.id.lanHostInput);
        portInput = findViewById(R.id.lanPortInput);
        pinInput = findViewById(R.id.lanPinInput);
        progress = findViewById(R.id.lanProgress);
        MaterialButton addShare = findViewById(R.id.lanAddShare);
        MaterialButton discover = findViewById(R.id.lanDiscover);
        MaterialButton browse = findViewById(R.id.lanBrowse);
        MaterialButton sendFile = findViewById(R.id.lanSendFile);
        MaterialButton sendText = findViewById(R.id.lanSendText);

        sessionPin = String.format(Locale.US, "%06d", random.nextInt(1_000_000));
        pinView.setText(getString(R.string.lan_pin_label, sessionPin));
        incomingDir = new File(sharedRoot(), "lan_received");
        downloadsDir = new File(sharedRoot(), "lan_downloads");
        incomingView.setText(getString(R.string.lan_incoming_label, incomingDir.getAbsolutePath()));
        portInput.setText(String.valueOf(LanTransferProtocol.DEFAULT_PORT));
        addressView.setText(getString(R.string.lan_address_label, "—"));

        serverSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (checked) startServer();
            else stopServer();
        });
        addShare.setOnClickListener(v -> sharePicker.launch(new String[]{"*/*"}));
        sendFile.setOnClickListener(v -> withLocalNetworkAccess(
                () -> sendPicker.launch(new String[]{"*/*"})));
        sendText.setOnClickListener(v -> showSendTextDialog());
        discover.setOnClickListener(v -> discoverPeers());
        browse.setOnClickListener(v -> browseShares());
        refreshShares();
        showReceiverStopped();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (server == null || stoppingReceiver) showReceiverStopped();
        if (pendingNetworkAction == null && (server != null || discovery != null)
                && !permissionAccess.isGranted()) {
            stopServer();
            showPermissionDenied();
        }
    }

    @Override
    protected void onDestroy() {
        pendingNetworkAction = null;
        handler.removeCallbacksAndMessages(null);
        stopDiscovery();
        stopServer();
        super.onDestroy();
    }

    // ------------------------------------------------------------------
    // receive server

    private void startServer() {
        if (stoppingReceiver || !receiverShutdown.isDone()) {
            showReceiverStopped();
            return;
        }
        withLocalNetworkAccess(this::startServerGranted);
    }

    private void startServerGranted() {
        if (stoppingReceiver || !receiverShutdown.isDone()) {
            showReceiverStopped();
            return;
        }
        if (server != null || !serverSwitch.isChecked()) return;
        Integer port = parsePort();
        if (port == null) {
            serverSwitch.setChecked(false);
            MpFeedback.show(this, getString(R.string.lan_bad_port), null);
            return;
        }
        serverSwitch.setEnabled(false);
        serverStatus.setText(getString(R.string.lan_server_running, port));
        final String deviceName = shortenedDeviceName();
        LanTransferServer created = receiverFactory.create(
                incomingDir, deviceName, sessionPin, port);
        created.setListener(file -> AppExecutors.runOnUiIfAlive(this,
                () -> {
                    if (server == created && !stoppingReceiver) MpFeedback.show(this,
                            getString(R.string.lan_upload_received, file.getName()), null);
                }));
        // Own the resource BEFORE starting it. Destruction always closes it, even if
        // the worker has not run yet or its eventual UI callback is dropped.
        server = created;
        receiverExecutor.execute(() -> {
            Exception failure = null;
            try {
                created.start();
            } catch (Exception e) {
                failure = e;
                created.close();
            }
            final Exception error = failure;
            if (!AppExecutors.isActivityAlive(this)) {
                created.close();
                return;
            }
            AppExecutors.runOnUiIfAlive(this, () -> {
                // Stop retains ownership until its background close completes. An
                // obsolete callback must never block the UI by closing that receiver.
                if (server != created || stoppingReceiver) return;
                if (!permissionAccess.isGranted()) {
                    stopServer();
                    showPermissionDenied();
                    return;
                }
                serverSwitch.setEnabled(true);
                if (error != null) {
                    server = null; // The startup worker already closed this failed receiver.
                    serverSwitch.setChecked(false);
                    serverStatus.setText(getString(R.string.lan_server_error, Exceptions.briefMessage(error)));
                    return;
                }
                for (File file : sharedFiles) {
                    try {
                        created.share(file);
                    } catch (Exception ignored) {
                    }
                }
                advertisement = networkServices.register(this,
                        deviceName, created.port());
                serverStatus.setText(getString(R.string.lan_server_running, created.port()));
                addressView.setText(getString(R.string.lan_address_label,
                        localAddresses(created.port())));
            });
        });
    }

    private void stopServer() {
        stopDiscovery();
        if (advertisement != null) {
            advertisement.stop();
            advertisement = null;
        }
        if (server != null && !stoppingReceiver) {
            LanTransferServer stopping = server;
            stoppingReceiver = true;
            // Signal even a queued startup immediately, without waiting for a commit's
            // monitor. close() remains the terminal barrier and always runs off the UI.
            stopping.requestStop();
            CompletableFuture<Void> closed = new CompletableFuture<>();
            receiverShutdown = CompletableFuture.allOf(receiverShutdown, closed);
            AppExecutors.io().execute(() -> {
                try {
                    stopping.close();
                } finally {
                    closed.complete(null);
                    AppExecutors.runOnUiIfAlive(this, () -> {
                        if (server != stopping) return;
                        server = null;
                        stoppingReceiver = false;
                        showReceiverStopped();
                    });
                }
            });
        }
        showReceiverStopped();
    }

    private void showReceiverStopped() {
        CompletableFuture<Void> shutdown = receiverShutdown;
        boolean pending = stoppingReceiver || !shutdown.isDone();
        if (serverSwitch != null) serverSwitch.setEnabled(!pending);
        if (serverStatus != null) serverStatus.setText(pending
                ? R.string.lan_server_stopping : R.string.lan_server_stopped);
        if (addressView != null) {
            addressView.setText(getString(R.string.lan_address_label, "—"));
        }
        if (serverSwitch != null && serverSwitch.isChecked()) {
            serverSwitch.setOnCheckedChangeListener(null);
            serverSwitch.setChecked(false);
            serverSwitch.setOnCheckedChangeListener((button, checked) -> {
                if (checked) startServer();
                else stopServer();
            });
        }
        if (pending && watchedShutdown != shutdown) {
            watchedShutdown = shutdown;
            shutdown.thenRun(() -> AppExecutors.runOnUiIfAlive(this, () -> {
                if (server == null || stoppingReceiver) showReceiverStopped();
            }));
        }
    }

    private void addShare(Uri uri) {
        final String name = displayName(uri);
        AppExecutors.io().execute(() -> {
            File target = null;
            Exception failure = null;
            try {
                target = copyUri(uri, new File(getCacheDir(), "lan_shared"), name);
            } catch (Exception e) {
                failure = e;
            }
            final File copied = target;
            final Exception error = failure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (error != null) {
                    MpFeedback.show(this, getString(R.string.lan_error, Exceptions.briefMessage(error)), null);
                    return;
                }
                sharedFiles.add(copied);
                if (server != null) {
                    try {
                        server.share(copied);
                    } catch (Exception ignored) {
                    }
                }
                refreshShares();
            });
        });
    }

    private void refreshShares() {
        sharesContainer.removeAllViews();
        if (sharedFiles.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.lan_shares_empty);
            empty.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            empty.setAlpha(0.7f);
            sharesContainer.addView(empty);
            return;
        }
        for (File file : sharedFiles) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(this);
            label.setText(file.getName() + "\n" + formatBytes(file.length()));
            label.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            row.addView(label, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            MaterialButton remove = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            remove.setText(R.string.lan_remove_share);
            remove.setOnClickListener(v -> removeShare(file));
            row.addView(remove, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            sharesContainer.addView(row);
        }
    }

    private void removeShare(File file) {
        sharedFiles.remove(file);
        if (server != null) {
            for (LanTransferServer.Share share : server.shares()) {
                if (share.file().getAbsolutePath().equals(file.getAbsolutePath())) {
                    server.unshare(share.token());
                    break;
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
        refreshShares();
    }

    // ------------------------------------------------------------------
    // sending

    private void showSendTextDialog() {
        withLocalNetworkAccess(this::showSendTextDialogGranted);
    }

    private void showSendTextDialogGranted() {
        final Target target = targetOrWarn();
        if (target == null) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context context = builder.getContext();
        TextInputLayout textField = MpFields.outlinedText(context,
                getString(R.string.lan_text_hint), null, true);
        TextInputLayout nameField = MpFields.outlinedText(context,
                getString(R.string.lan_text_name_hint), null, false);
        final TextInputEditText text = (TextInputEditText) textField.getEditText();
        final TextInputEditText name = (TextInputEditText) nameField.getEditText();
        if (name != null) {
            name.setText("note-" + System.currentTimeMillis() + ".txt");
        }
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(textField);
        container.addView(nameField);
        builder.setTitle(R.string.lan_send_text)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String body = text == null || text.getText() == null
                            ? "" : text.getText().toString();
                    if (body.isEmpty()) {
                        MpFeedback.show(this, getString(R.string.lan_text_empty), null);
                        return;
                    }
                    String fileName = name == null || name.getText() == null
                            ? "note.txt" : name.getText().toString();
                    sendText(target, fileName, body);
                })
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showHorizontal(builder);
    }

    private void sendText(Target target, String name, String body) {
        withLocalNetworkAccess(() -> sendTextGranted(target, name, body));
    }

    private void sendTextGranted(Target target, String name, String body) {
        showProgress(getString(R.string.lan_sending, name));
        AtomicInteger lastPercent = new AtomicInteger(-1);
        LanTransferClient.Progress listener = (done, total) ->
                publishPercent(lastPercent, done, total);
        AppExecutors.io().execute(() -> {
            Exception failure = null;
            LanTransferClient.UploadResult result = null;
            try {
                result = client.uploadText(target.host(), target.port(),
                        target.pin(), name, body, listener);
            } catch (Exception e) {
                failure = e;
            }
            final LanTransferClient.UploadResult uploaded = result;
            final Exception error = failure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                hideProgress();
                if (error != null) {
                    sendStatus.setText(getString(R.string.lan_error, Exceptions.briefMessage(error)));
                    return;
                }
                sendStatus.setText(getString(R.string.lan_sent, uploaded.name()));
            });
        });
    }

    private void sendFile(Uri uri) {
        withLocalNetworkAccess(() -> sendFileGranted(uri));
    }

    private void sendFileGranted(Uri uri) {
        final Target target = targetOrWarn();
        if (target == null) return;
        final String name = displayName(uri);
        AppExecutors.io().execute(() -> {
            File staged = null;
            Exception failure = null;
            try {
                staged = copyUri(uri, new File(getCacheDir(), "lan_outgoing"), name);
            } catch (Exception e) {
                failure = e;
            }
            final File file = staged;
            final Exception copyError = failure;
            if (copyError != null) {
                AppExecutors.runOnUiIfAlive(this, () -> {
                    sendStatus.setText(getString(R.string.lan_error, Exceptions.briefMessage(copyError)));
                    MpFeedback.show(this, getString(R.string.lan_error, Exceptions.briefMessage(copyError)), null);
                });
                return;
            }
            final AtomicInteger lastPercent = new AtomicInteger(-1);
            AppExecutors.runOnUiIfAlive(this,
                    () -> showProgress(getString(R.string.lan_sending, file.getName())));
            Exception uploadFailure = null;
            LanTransferClient.UploadResult result = null;
            try {
                result = client.upload(target.host(), target.port(), target.pin(), file,
                        (done, total) -> publishPercent(lastPercent, done, total));
            } catch (Exception e) {
                uploadFailure = e;
            } finally {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
            final LanTransferClient.UploadResult uploaded = result;
            final Exception error = uploadFailure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                hideProgress();
                if (error != null) {
                    sendStatus.setText(getString(R.string.lan_error, Exceptions.briefMessage(error)));
                    return;
                }
                sendStatus.setText(getString(R.string.lan_sent, uploaded.name()));
            });
        });
    }

    private void browseShares() {
        withLocalNetworkAccess(this::browseSharesGranted);
    }

    private void browseSharesGranted() {
        final Target target = targetOrWarn();
        if (target == null) return;
        sendStatus.setText(R.string.lan_searching);
        AppExecutors.io().execute(() -> {
            List<LanTransferClient.Share> shares = null;
            Exception failure = null;
            try {
                shares = client.shares(target.host(), target.port(), target.pin());
            } catch (Exception e) {
                failure = e;
            }
            final List<LanTransferClient.Share> found = shares;
            final Exception error = failure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                sendStatus.setText("");
                if (error != null) {
                    sendStatus.setText(getString(R.string.lan_error, Exceptions.briefMessage(error)));
                    return;
                }
                if (found == null || found.isEmpty()) {
                    MpFeedback.show(this, getString(R.string.lan_no_shares), null);
                    return;
                }
                CharSequence[] labels = new CharSequence[found.size()];
                for (int i = 0; i < found.size(); i++) {
                    LanTransferClient.Share share = found.get(i);
                    labels[i] = share.name() + " · " + formatBytes(share.size());
                }
                DialogUtil.showHorizontal(BaseDialog.builder(this)
                        .setTitle(R.string.lan_shares_title)
                        .setItems(labels, (dialog, which) -> download(target, found.get(which)))
                        .setNegativeButton(android.R.string.cancel, null));
            });
        });
    }

    private void download(Target target, LanTransferClient.Share share) {
        withLocalNetworkAccess(() -> downloadGranted(target, share));
    }

    private void downloadGranted(Target target, LanTransferClient.Share share) {
        if (!downloadsDir.isDirectory() && !downloadsDir.mkdirs()
                && !downloadsDir.isDirectory()) {
            sendStatus.setText(getString(R.string.lan_error,
                    "Cannot create " + downloadsDir));
            return;
        }
        File destination = new File(downloadsDir, LanTransferServer.safeName(share.name()));
        showProgress(getString(R.string.lan_downloading, share.name()));
        AtomicInteger lastPercent = new AtomicInteger(-1);
        AppExecutors.io().execute(() -> {
            Exception failure = null;
            File saved = null;
            try {
                saved = client.download(target.host(), target.port(), target.pin(), share,
                        destination, (done, total) -> publishPercent(lastPercent, done, total));
            } catch (Exception e) {
                failure = e;
            }
            final File downloaded = saved;
            final Exception error = failure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                hideProgress();
                if (error != null) {
                    sendStatus.setText(getString(R.string.lan_error, Exceptions.briefMessage(error)));
                    return;
                }
                sendStatus.setText(getString(R.string.lan_downloaded,
                        downloaded.getAbsolutePath()));
            });
        });
    }

    // ------------------------------------------------------------------
    // discovery

    private void discoverPeers() {
        withLocalNetworkAccess(this::discoverPeersGranted);
    }

    private void discoverPeersGranted() {
        stopDiscovery();
        peers.clear();
        final int generation = discoveryGeneration;
        sendStatus.setText(R.string.lan_searching);
        // Always finish, including when NSD never reports a single peer.
        peerTimeout = () -> {
            if (generation == discoveryGeneration && AppExecutors.isActivityAlive(this)) showPeers();
        };
        handler.postDelayed(peerTimeout, discoveryWindowMillis);
        discovery = networkServices.discover(this, new LanTransferNsd.DiscoveryListener() {
            @Override public void onPeer(String name, String host, int port) {
                handler.post(() -> {
                    if (generation != discoveryGeneration
                            || !AppExecutors.isActivityAlive(LanTransferActivity.this)) return;
                    peers.put(host + ":" + port, new Peer(name, host, port));
                });
            }

            @Override public void onError(String message) {
                handler.post(() -> {
                    if (generation != discoveryGeneration
                            || !AppExecutors.isActivityAlive(LanTransferActivity.this)) return;
                    stopDiscovery();
                    sendStatus.setText(getString(R.string.lan_error, message));
                });
            }
        });
    }

    private void showPeers() {
        stopDiscovery();
        sendStatus.setText("");
        if (peers.isEmpty()) {
            sendStatus.setText(R.string.lan_no_peers);
            MpFeedback.show(this, getString(R.string.lan_no_peers), null);
            return;
        }
        List<Peer> found = new ArrayList<>(peers.values());
        CharSequence[] labels = new CharSequence[found.size()];
        for (int i = 0; i < found.size(); i++) {
            Peer peer = found.get(i);
            labels[i] = getString(R.string.lan_peer_label,
                    peer.name(), peer.host(), peer.port());
        }
        DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.lan_devices)
                .setItems(labels, (dialog, which) -> {
                    Peer peer = found.get(which);
                    hostInput.setText(peer.host());
                    portInput.setText(String.valueOf(peer.port()));
                    checkPeer(peer);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void checkPeer(Peer peer) {
        withLocalNetworkAccess(() -> checkPeerGranted(peer));
    }

    private void checkPeerGranted(Peer peer) {
        AppExecutors.io().execute(() -> {
            String detail;
            try {
                LanTransferClient.Info info = client.info(peer.host(), peer.port());
                detail = getString(R.string.lan_peer_info, info.name(), info.version());
            } catch (Exception e) {
                detail = getString(R.string.lan_error, Exceptions.briefMessage(e));
            }
            final String text = detail;
            AppExecutors.runOnUiIfAlive(this, () -> sendStatus.setText(text));
        });
    }

    private void stopDiscovery() {
        discoveryGeneration++;
        boolean wasDiscovering = peerTimeout != null || discovery != null;
        if (peerTimeout != null) {
            handler.removeCallbacks(peerTimeout);
            peerTimeout = null;
        }
        if (discovery != null) {
            discovery.stop();
            discovery = null;
        }
        if (wasDiscovering && sendStatus != null
                && getString(R.string.lan_searching).contentEquals(sendStatus.getText())) {
            sendStatus.setText("");
        }
    }

    // ------------------------------------------------------------------
    // helpers

    private void withLocalNetworkAccess(Runnable action) {
        if (!AppExecutors.isActivityAlive(this)) return;
        if (permissionAccess.isGranted()) {
            action.run();
            return;
        }
        if (pendingNetworkAction != null) return;
        pendingNetworkAction = action;
        permissionAccess.request();
    }

    public void onLocalNetworkPermissionResult(boolean granted) {
        Runnable action = pendingNetworkAction;
        pendingNetworkAction = null;
        if (!AppExecutors.isActivityAlive(this)) return;
        if (granted && permissionAccess.isGranted()) {
            if (action != null) action.run();
        } else {
            stopServer();
            showPermissionDenied();
        }
    }

    private void showPermissionDenied() {
        hideProgress();
        sendStatus.setText(R.string.lan_permission_denied);
        MpFeedback.show(this, getString(R.string.lan_permission_denied), null);
    }

    private Target targetOrWarn() {
        String host = text(hostInput).trim();
        if (host.isEmpty()) {
            MpFeedback.show(this, getString(R.string.lan_bad_host), null);
            return null;
        }
        Integer port = parsePort();
        if (port == null) {
            MpFeedback.show(this, getString(R.string.lan_bad_port), null);
            return null;
        }
        String pin = text(pinInput).trim();
        if (pin.length() < 4) {
            MpFeedback.show(this, getString(R.string.lan_bad_pin), null);
            return null;
        }
        return new Target(host, port, pin);
    }

    private Integer parsePort() {
        try {
            int port = Integer.parseInt(text(portInput).trim());
            return port >= 1024 && port <= 65535 ? port : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void showProgress(String label) {
        progress.setVisibility(android.view.View.VISIBLE);
        progress.setProgress(0);
        sendStatus.setText(label);
    }

    private void hideProgress() {
        progress.setVisibility(android.view.View.GONE);
    }

    private void publishPercent(AtomicInteger last, long done, long total) {
        if (total <= 0) return;
        int percent = (int) Math.min(100, done * 100 / total);
        if (last.getAndSet(percent) == percent) return;
        AppExecutors.runOnUiIfAlive(this, () -> {
            progress.setVisibility(android.view.View.VISIBLE);
            progress.setProgress(percent);
        });
    }

    private File copyUri(Uri uri, File directory, String fallbackName) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Cannot create " + directory);
        }
        String name = LanTransferServer.safeName(fallbackName);
        File target = new File(directory,
                System.currentTimeMillis() + "-" + name);
        ContentResolver resolver = getContentResolver();
        try (InputStream in = resolver.openInputStream(uri);
             FileOutputStream out = new FileOutputStream(target)) {
            if (in == null) throw new IOException("Cannot read the picked file");
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
        }
        return target;
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                return cursor.getString(0);
            }
        } catch (Exception ignored) {
        }
        String last = uri.getLastPathSegment();
        return last == null ? "payload.bin" : last;
    }

    private String shortenedDeviceName() {
        String model = Build.MODEL == null ? "Android" : Build.MODEL.trim();
        if (model.isEmpty()) model = "Android";
        return model + " (MP Manager)";
    }

    private File sharedRoot() {
        File external = getExternalFilesDir(null);
        return external != null ? external : getFilesDir();
    }

    private static String localAddresses(int port) {
        StringBuilder builder = new StringBuilder();
        try {
            for (NetworkInterface network : Collections.list(
                    NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp() || network.isLoopback()) continue;
                for (InetAddress address : Collections.list(network.getInetAddresses())) {
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()) {
                        continue;
                    }
                    if (builder.length() > 0) builder.append(", ");
                    builder.append("http://").append(address.getHostAddress())
                            .append(':').append(port);
                }
            }
        } catch (Exception ignored) {
        }
        if (builder.length() == 0) builder.append("http://127.0.0.1:").append(port);
        return builder.toString();
    }

    private static String text(TextInputEditText input) {
        return input == null || input.getText() == null ? "" : input.getText().toString();
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024f);
        if (bytes < 1024L * 1024 * 1024) {
            return String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f));
        }
        return String.format(Locale.US, "%.1f GB", bytes / (1024f * 1024f * 1024f));
    }
}
