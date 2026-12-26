package io.github.abdurazaaqmohammed.ui.network.sftp;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.text.ClipboardManager;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.files.network.SftpServerConfig;
import io.github.abdurazaaqmohammed.feature.files.network.SftpServerService;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/** Configuration panel for the user-started SFTP server. */
public final class SftpServerActivity extends BaseActivity {
    private static final String PREFS = "sftp_server_settings";
    private static final String PREF_PORT = "port";
    private static final String PREF_USERNAME = "username";
    private static final String PREF_ROOT = "root";

    private TextView status;
    private TextView address;
    private MaterialButton toggle;
    private EditText portInput;
    private EditText rootInput;
    private EditText usernameInput;
    private EditText passwordInput;
    private ActivityResultLauncher<String> localNetworkPermission;
    private ActivityResultLauncher<String> notificationPermission;

    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            refreshStatus();
            handler.postDelayed(this, 1200);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sftp_server);
        localNetworkPermission = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (granted) requestStartPermissions();
            else feedback(R.string.network_permission_denied);
        });
        notificationPermission = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (!granted) feedback(R.string.sftp_server_notification_permission);
            // Notification access is useful for the stop action, but must not prevent the
            // explicitly requested file server from starting.
            startServerFromForm();
        });

        MaterialToolbar toolbar = findViewById(R.id.sftpServerToolbar);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());
        status = findViewById(R.id.sftpServerStatus);
        address = findViewById(R.id.sftpServerAddress);
        toggle = findViewById(R.id.sftpServerToggle);
        portInput = findViewById(R.id.sftpServerPort);
        rootInput = findViewById(R.id.sftpServerRoot);
        usernameInput = findViewById(R.id.sftpServerUsername);
        passwordInput = findViewById(R.id.sftpServerPassword);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        portInput.setText(String.valueOf(prefs.getInt(PREF_PORT, 2222)));
        rootInput.setText(prefs.getString(PREF_ROOT, defaultRoot().getAbsolutePath()));
        usernameInput.setText(prefs.getString(PREF_USERNAME, "mpmanager"));
        if (SftpServerService.isActive()) {
            portInput.setText(String.valueOf(SftpServerService.getActivePort()));
            rootInput.setText(SftpServerService.getActiveRoot());
            usernameInput.setText(SftpServerService.getActiveUsername());
        }
        address.setOnClickListener(v -> copy(address.getText().toString()));
        toggle.setOnClickListener(v -> {
            if (SftpServerService.isActive()) {
                stopService(new Intent(this, SftpServerService.class));
                feedback(R.string.sftp_server_stopped_toast);
            } else {
                requestStartPermissions();
            }
            refreshStatus();
        });
    }

    private void requestStartPermissions() {
        if (Build.VERSION.SDK_INT >= 37
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_LOCAL_NETWORK)
                != PackageManager.PERMISSION_GRANTED) {
            localNetworkPermission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK);
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
            return;
        }
        startServerFromForm();
    }

    private void startServerFromForm() {
        final int port;
        try {
            port = Integer.parseInt(portInput.getText().toString().trim());
            if (port < 1024 || port > 65535) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            portInput.setError(getString(R.string.sftp_server_port_invalid));
            portInput.requestFocus();
            return;
        }

        final SftpServerConfig config;
        String username = usernameInput.getText().toString().trim();
        String password = passwordInput.getText().toString();
        java.io.File root = new java.io.File(rootInput.getText().toString().trim());
        if (!SftpServerConfig.isValidUsername(username)) {
            usernameInput.setError(getString(R.string.sftp_server_username_invalid));
            usernameInput.requestFocus();
            return;
        }
        if (!SftpServerConfig.isValidPassword(password)) {
            passwordInput.setError(getString(R.string.sftp_server_password_invalid));
            passwordInput.requestFocus();
            return;
        }
        if (!SftpServerConfig.isValidRoot(root)) {
            rootInput.setError(getString(R.string.sftp_server_root_invalid));
            rootInput.requestFocus();
            return;
        }
        try {
            config = new SftpServerConfig(port, username, password, root);
        } catch (IllegalArgumentException e) {
            rootInput.setError(getString(R.string.sftp_server_root_invalid));
            rootInput.requestFocus();
            return;
        }

        if (SftpServerService.needsSharedRootConfirmation(this, config.root)) {
            applyChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.sftp_server_share_all_title)
                    .setMessage(R.string.sftp_server_share_all_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.sftp_server_continue, (dialog, which) -> {
                        SftpServerService.markSharedRootConfirmed(this, config.root);
                        startServer(config);
                    })));
            return;
        }
        startServer(config);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private void startServer(SftpServerConfig config) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putInt(PREF_PORT, config.port)
                .putString(PREF_USERNAME, config.username)
                .putString(PREF_ROOT, config.root.getAbsolutePath())
                .apply();
        passwordInput.setError(null);
        passwordInput.setText(""); // The password is held only by the running service, never saved in preferences.
        ContextCompat.startForegroundService(this, SftpServerService.startIntent(this, config));
        // Actual startup is reported asynchronously via the service state/notification,
        // which refreshStatus() reflects. Do not claim success before the server is running.
        refreshStatus();
    }

    private java.io.File defaultRoot() {
        java.io.File external = getExternalFilesDir(null);
        java.io.File root = external == null ? new java.io.File(getFilesDir(), "SftpShared")
                : new java.io.File(external, "SftpShared");
        if (!root.isDirectory()) root.mkdirs();
        return root;
    }

    private void refreshStatus() {
        boolean active = SftpServerService.isActive();
        String state = SftpServerService.getState();
        if ("starting".equals(state)) status.setText(R.string.sftp_server_status_starting);
        else if ("running".equals(state)) status.setText(R.string.sftp_server_status_running);
        else if ("stopping".equals(state)) status.setText(R.string.sftp_server_status_stopping);
        else if ("error".equals(state)) status.setText(getString(R.string.sftp_server_status_error,
                SftpServerService.getLastError()));
        else status.setText(R.string.sftp_server_status_stopped);

        int port = active ? SftpServerService.getActivePort() : parsePortOrDefault();
        address.setText("sftp://" + currentAddress() + ":" + port);
        toggle.setText(active ? R.string.sftp_server_stop : R.string.sftp_server_start);
        portInput.setEnabled(!active);
        rootInput.setEnabled(!active);
        usernameInput.setEnabled(!active);
        passwordInput.setEnabled(!active);
        if (active && passwordInput.length() > 0) passwordInput.setText("");
    }

    private int parsePortOrDefault() {
        try { return Integer.parseInt(portInput.getText().toString().trim()); }
        catch (Exception ignored) { return 2222; }
    }

    private String currentAddress() {
        try {
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp() || network.isLoopback()) continue;
                for (InetAddress candidate : Collections.list(network.getInetAddresses())) {
                    if (candidate instanceof Inet4Address && candidate.isSiteLocalAddress()
                            && !candidate.isLoopbackAddress()) return candidate.getHostAddress();
                }
            }
        } catch (Exception ignored) {
        }
        WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifi != null) {
            int ip = wifi.getConnectionInfo().getIpAddress();
            if (ip != 0) return (ip & 0xff) + "." + ((ip >> 8) & 0xff) + "."
                    + ((ip >> 16) & 0xff) + "." + ((ip >> 24) & 0xff);
        }
        return "127.0.0.1";
    }

    // This form layout has no bottom bar, so feedback is unanchored.
    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, null);
    }

    private void feedback(@StringRes int messageRes) {
        feedback(getString(messageRes));
    }

    @SuppressWarnings("deprecation")
    private void copy(String text) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setText(text);
            feedback(R.string.copied);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        refreshStatus();
        handler.postDelayed(refresh, 1200);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresh);
    }
}
