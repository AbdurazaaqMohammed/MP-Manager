package io.github.abdu.ui.network.lan;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsNetPlayer;
import io.github.abdu.domain.network.common.ValidationResult;
import io.github.abdu.domain.network.lan.LanDiscoveryListener;
import io.github.abdu.domain.network.lan.LanNsdRegistration;
import io.github.abdu.domain.network.lan.LanReceiverSession;
import io.github.abdu.domain.network.lan.LanShare;
import io.github.abdu.domain.network.lan.LanTransferPort;
import io.github.abdu.domain.network.lan.LanUploadResult;
import io.github.abdu.feature.lan.LanTransferNsd;
import io.github.abdu.domain.network.lan.LanTransferServer;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.domain.files.ByteUnitFormatRules;





/**
 * Peer-to-peer LAN transfer screen: runs a PIN-guarded receiver, advertises it
 * over NSD, and sends files or text to another MP Manager instance. The
 * receiver stops when this screen closes. A publication already in progress
 * may finish on a worker before shutdown completes.
 */
public class LanTransferActivity extends BaseActivity {
    // Shared across screen recreation: no receiver can restart until all previous
    // close() calls have returned, including an admitted exclusive-copy publication.
    static volatile CompletableFuture<Void> receiverShutdown = CompletableFuture.completedFuture(null);

    record Peer(String name, String host, int port) {
    }

    private record Target(String host, int port, String pin) {
    }

    final LanTransferPort transferPort = UiPortsNetPlayer.netLanTransferPort();
    final Handler handler = AppExecutors.mainHandler();
    final List<File> sharedFiles = new ArrayList<>();
    final Map<String, Peer> peers = new LinkedHashMap<>();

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
            return transferPort.hasLocalNetworkAccess();
        }

        @Override public void request() {
            networkPermission.launch(transferPort.localNetworkPermissionName());
        }
    };

    public NetworkServices networkServices = new NetworkServices() {
        @Override public LanTransferNsd.Registration register(Context context, String name, int port) {
            LanNsdRegistration registration = transferPort.advertise(name, port);
            return registration == null ? () -> { } : registration::stop;
        }

        @Override public LanTransferNsd.Registration discover(Context context,
                LanTransferNsd.DiscoveryListener listener) {
            LanNsdRegistration registration = transferPort.discoverPeers(new LanDiscoveryListener() {
                @Override public void onPeer(String name, String host, int port) {
                    if (listener != null) listener.onPeer(name, host, port);
                }

                @Override public void onError(String message) {
                    if (listener != null) listener.onError(message);
                }
            });
            return registration == null ? () -> { } : registration::stop;
        }
    };
    public Executor receiverExecutor = AppExecutors.io();
    public ReceiverFactory receiverFactory = LanTransferServer::new;
    public long discoveryWindowMillis = 3_000;

    MaterialSwitch serverSwitch;
    TextView serverStatus;
    private TextView pinView;
    TextView addressView;
    private TextView incomingView;
    TextView sendStatus;
    LinearLayout sharesContainer;
    TextInputEditText hostInput;
    TextInputEditText portInput;
    private TextInputEditText pinInput;
    private ProgressBar progress;

    LanReceiverSession server;
    boolean stoppingReceiver;
    CompletableFuture<Void> watchedShutdown;
    LanTransferNsd.Registration advertisement;
    LanTransferNsd.Registration discovery;
    String sessionPin;
    File incomingDir;
    private File downloadsDir;
    private Runnable pendingNetworkAction;
    Runnable peerTimeout;
    int discoveryGeneration;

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

        sessionPin = transferPort.generateSessionPin();
        pinView.setText(getString(R.string.lan_pin_label, sessionPin));
        incomingDir = new File(transferPort.defaultIncomingDirPath());
        downloadsDir = new File(transferPort.defaultDownloadsDirPath());
        incomingView.setText(getString(R.string.lan_incoming_label, incomingDir.getAbsolutePath()));
        portInput.setText(String.valueOf(transferPort.defaultPort()));
        addressView.setText(getString(R.string.lan_address_label, "—"));

        serverSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (checked) LanTransferReceiverOps.startServer(this);
            else stopServer();
        });
        addShare.setOnClickListener(v -> sharePicker.launch(new String[]{"*/*"}));
        sendFile.setOnClickListener(v -> withLocalNetworkAccess(
                () -> sendPicker.launch(new String[]{"*/*"})));
        sendText.setOnClickListener(v -> showSendTextDialog());
        discover.setOnClickListener(v -> discoverPeers());
        browse.setOnClickListener(v -> browseShares());
        LanTransferShareOps.refreshShares(this);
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



    private void stopServer() { LanTransferReceiverOps.stopServer(this); }
    private void showReceiverStopped() { LanTransferReceiverOps.showReceiverStopped(this); }
    private void addShare(Uri uri) { LanTransferShareOps.addShare(this, uri); }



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
        DialogUtil.showStyled(builder);
    }

    private void sendText(Target target, String name, String body) {
        withLocalNetworkAccess(() -> sendTextGranted(target, name, body));
    }

    private void sendTextGranted(Target target, String name, String body) {
        showProgress(getString(R.string.lan_sending, name));
        AtomicInteger lastPercent = new AtomicInteger(-1);
        AppExecutors.io().execute(() -> {
            Exception failure = null;
            LanUploadResult result = null;
            try {
                result = transferPort.uploadText(target.host(), target.port(),
                        target.pin(), name, body,
                        (done, total) -> publishPercent(lastPercent, done, total));
            } catch (Exception e) {
                failure = e;
            }
            final LanUploadResult uploaded = result;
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
        AppExecutors.io().execute(() -> {
            String staged = null;
            Exception failure = null;
            try {
                staged = transferPort.stageOutgoingUri(uri.toString());
            } catch (Exception e) {
                failure = e;
            }
            final String stagedPath = staged;
            final Exception copyError = failure;
            if (copyError != null) {
                AppExecutors.runOnUiIfAlive(this, () -> {
                    sendStatus.setText(getString(R.string.lan_error, Exceptions.briefMessage(copyError)));
                    MpFeedback.show(this, getString(R.string.lan_error, Exceptions.briefMessage(copyError)), null);
                });
                return;
            }
            final File file = new File(stagedPath);
            final AtomicInteger lastPercent = new AtomicInteger(-1);
            AppExecutors.runOnUiIfAlive(this,
                    () -> showProgress(getString(R.string.lan_sending, file.getName())));
            Exception uploadFailure = null;
            LanUploadResult result = null;
            try {
                result = transferPort.upload(target.host(), target.port(), target.pin(),
                        file.getPath(), (done, total) -> publishPercent(lastPercent, done, total));
            } catch (Exception e) {
                uploadFailure = e;
            } finally {
                transferPort.deleteFile(file.getAbsolutePath());
            }
            final LanUploadResult uploaded = result;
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
            List<LanShare> shares = null;
            Exception failure = null;
            try {
                shares = transferPort.shares(target.host(), target.port(), target.pin());
            } catch (Exception e) {
                failure = e;
            }
            final List<LanShare> found = shares;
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
                    LanShare share = found.get(i);
                    labels[i] = share.name() + " · " + formatBytes(share.size());
                }
                DialogUtil.showStyled(BaseDialog.builder(this)
                        .setTitle(R.string.lan_shares_title)
                        .setItems(labels, (dialog, which) -> download(target, found.get(which)))
                        .setNegativeButton(android.R.string.cancel, null));
            });
        });
    }

    private void download(Target target, LanShare share) {
        withLocalNetworkAccess(() -> downloadGranted(target, share));
    }

    private void downloadGranted(Target target, LanShare share) {
        if (!transferPort.ensureDirectory(downloadsDir.getAbsolutePath())) {
            sendStatus.setText(getString(R.string.lan_error,
                    "Cannot create " + downloadsDir));
            return;
        }
        String destinationPath = transferPort.safeDownloadPath(
                downloadsDir.getAbsolutePath(), share.name());
        showProgress(getString(R.string.lan_downloading, share.name()));
        AtomicInteger lastPercent = new AtomicInteger(-1);
        AppExecutors.io().execute(() -> {
            Exception failure = null;
            String saved = null;
            try {
                saved = transferPort.download(target.host(), target.port(), target.pin(), share,
                        destinationPath, (done, total) -> publishPercent(lastPercent, done, total));
            } catch (Exception e) {
                failure = e;
            }
            final String downloadedPath = saved;
            final Exception error = failure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                hideProgress();
                if (error != null) {
                    sendStatus.setText(getString(R.string.lan_error, Exceptions.briefMessage(error)));
                    return;
                }
                sendStatus.setText(getString(R.string.lan_downloaded, downloadedPath));
            });
        });
    }

    // ------------------------------------------------------------------
    // discovery

    private void discoverPeers() { LanTransferDiscoveryOps.discoverPeers(this); }

    void discoverPeersGranted() {
        stopDiscovery();
        peers.clear();
        final int generation = discoveryGeneration;
        sendStatus.setText(R.string.lan_searching);
        // Always finish, including when NSD never reports a single peer.
        peerTimeout = () -> {
            if (generation == discoveryGeneration && AppExecutors.isActivityAlive(this)) LanTransferDiscoveryOps.showPeers(this);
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




    private void stopDiscovery() { LanTransferDiscoveryOps.stopDiscovery(this); }

    // ------------------------------------------------------------------
    // helpers

    void withLocalNetworkAccess(Runnable action) {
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

    void showPermissionDenied() {
        hideProgress();
        sendStatus.setText(R.string.lan_permission_denied);
        MpFeedback.show(this, getString(R.string.lan_permission_denied), null);
    }

    private Target targetOrWarn() {
        String host = text(hostInput).trim();
        int port = transferPort.parsePortOrDefault(text(portInput), -1);
        String pin = text(pinInput).trim();
        ValidationResult checked = transferPort.validateTarget(host, port, pin);
        if (!checked.valid()) {
            MpFeedback.show(this, checked.message(), null);
            return null;
        }
        return new Target(host, port, pin);
    }

    Integer parsePort() {
        int port = transferPort.parsePortOrDefault(text(portInput), -1);
        return transferPort.isValidPort(port) ? port : null;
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

    private static String text(TextInputEditText input) {
        return input == null || input.getText() == null ? "" : input.getText().toString();
    }
    static String formatBytes(long bytes) {
        return ByteUnitFormatRules.defaultInstance.formatBytes(bytes);
    }
}
