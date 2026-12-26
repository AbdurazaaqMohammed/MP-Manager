package io.github.abdurazaaqmohammed.ui.network.http;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PersistableBundle;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;

import java.io.File;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.httpserv.HttpFileServerService;
import io.github.abdurazaaqmohammed.feature.httpserv.HttpServerConfig;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;

/** Configuration panel for the HTTP file server, read-only until explicitly enabled. */
public final class HttpFileServerActivity extends BaseActivity {
    private static final String PREFS = "http_server_settings";
    private static final String PREF_PORT = "port";
    private static final String PREF_PIN = "pin";
    private static final String PREF_ROOT = "root";

    private TextView status;
    private TextView address;
    private MaterialButton toggle;
    private EditText portInput;
    private EditText rootInput;
    private EditText pinInput;
    private MaterialCheckBox writableInput;
    private TextView securityNote;
    private MaterialButton chooseRoot;
    private MaterialButton pinCopy;
    private MaterialButton pinNew;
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
        setContentView(R.layout.activity_http_file_server);
        localNetworkPermission = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (granted) requestStartPermissions();
                    else feedback(R.string.network_permission_denied);
                });
        notificationPermission = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (!granted) {
                        feedback(R.string.http_server_notification_permission);
                    }
                    // The stop action is useful, but notification access must not
                    // prevent the explicitly requested server from starting.
                    startServerFromForm();
                });

        MaterialToolbar toolbar = findViewById(R.id.httpServerToolbar);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());
        status = findViewById(R.id.httpServerStatus);
        address = findViewById(R.id.httpServerAddress);
        toggle = findViewById(R.id.httpServerToggle);
        portInput = findViewById(R.id.httpServerPort);
        rootInput = findViewById(R.id.httpServerRoot);
        pinInput = findViewById(R.id.httpServerPin);
        writableInput = findViewById(R.id.httpServerWritable);
        securityNote = findViewById(R.id.httpServerSecurityNote);
        chooseRoot = findViewById(R.id.httpServerChooseRoot);
        pinCopy = findViewById(R.id.httpServerPinCopy);
        pinNew = findViewById(R.id.httpServerPinNew);
        writableInput.setOnCheckedChangeListener((button, checked) -> updateSecurityNote());

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        portInput.setText(String.valueOf(prefs.getInt(PREF_PORT, HttpServerConfig.DEFAULT_PORT)));
        rootInput.setText(prefs.getString(PREF_ROOT, defaultRoot().getAbsolutePath()));
        pinInput.setText(prefs.getString(PREF_PIN, randomPin()));
        if (HttpFileServerService.isActive()) {
            portInput.setText(String.valueOf(HttpFileServerService.getActivePort()));
            rootInput.setText(HttpFileServerService.getActiveRoot());
            writableInput.setChecked(HttpFileServerService.isWritable());
        }
        address.setOnClickListener(v -> copy(address.getText().toString()));
        chooseRoot.setOnClickListener(v -> showRootPicker());
        pinCopy.setOnClickListener(v -> {
            String pin = pinInput.getText().toString().trim();
            if (!pin.isEmpty()) copySensitive(pin);
        });
        pinNew.setOnClickListener(v -> {
            pinInput.setText(randomPin());
            pinInput.setError(null);
            feedback(R.string.http_server_pin_regenerated);
        });
        toggle.setOnClickListener(v -> {
            if (HttpFileServerService.isActive()) {
                stopService(new Intent(this, HttpFileServerService.class));
                feedback(R.string.http_server_stopped_toast);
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
            portInput.setError(getString(R.string.http_server_port_invalid));
            portInput.requestFocus();
            return;
        }

        String pin = pinInput.getText().toString().trim();
        if (!HttpServerConfig.isValidPin(pin)) {
            pinInput.setError(getString(R.string.http_server_pin_invalid));
            pinInput.requestFocus();
            return;
        }
        File root = new File(rootInput.getText().toString().trim());
        if (!HttpServerConfig.isValidRoot(root)) {
            rootInput.setError(getString(R.string.http_server_root_invalid));
            rootInput.requestFocus();
            return;
        }

        final HttpServerConfig config;
        try {
            config = new HttpServerConfig(port, pin, root, writableInput.isChecked());
        } catch (IllegalArgumentException e) {
            rootInput.setError(getString(writableInput.isChecked()
                    ? R.string.http_server_root_writable_invalid : R.string.http_server_root_invalid));
            rootInput.requestFocus();
            return;
        }

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putInt(PREF_PORT, config.port)
                .putString(PREF_PIN, config.pin)
                .putString(PREF_ROOT, config.root.getAbsolutePath())
                .apply();
        ContextCompat.startForegroundService(this, HttpFileServerService.startIntent(this, config));
        // Startup is reported asynchronously through the service state, so the
        // screen never claims success before the listener is bound.
        refreshStatus();
    }

    private File defaultRoot() {
        File external = getExternalFilesDir(null);
        File root = external == null
                ? new File(getFilesDir(), "HttpShared")
                : new File(external, "HttpShared");
        if (!root.isDirectory()) root.mkdirs();
        return root;
    }

    /**
     * Lets the user pick the exposed folder with the in-app picker, which returns
     * a real filesystem path for the selected directory.
     */
    private void showRootPicker() {
        FilePickerDialog.Properties properties = new FilePickerDialog.Properties();
        properties.selection_mode = FilePickerDialog.SINGLE_MODE;
        properties.selection_type = FilePickerDialog.DIR_SELECT;
        properties.root = Environment.getExternalStorageDirectory();
        File current = new File(rootInput.getText().toString().trim());
        properties.offset = current.isDirectory() ? current : defaultRoot();
        properties.preferenceKey = "http_server_root";
        FilePickerDialog picker = new FilePickerDialog(this, properties);
        picker.setTitle(getString(R.string.http_server_choose_root));
        picker.setDialogSelectionListener(paths -> {
            if (paths == null || paths.length == 0) return;
            rootInput.setText(paths[0]);
            rootInput.setError(null);
        });
        picker.show();
    }

    private static String randomPin() {
        return String.format(Locale.ROOT, "%04d", new SecureRandom().nextInt(10000));
    }

    private void refreshStatus() {
        boolean active = HttpFileServerService.isActive();
        String currentState = HttpFileServerService.getState();
        if ("starting".equals(currentState)) status.setText(R.string.http_server_status_starting);
        else if ("running".equals(currentState)) status.setText(HttpFileServerService.isWritable()
                ? R.string.http_server_status_writable : R.string.http_server_status_running);
        else if ("stopping".equals(currentState)) status.setText(R.string.http_server_status_stopping);
        else if ("error".equals(currentState)) {
            status.setText(getString(R.string.http_server_status_error,
                    HttpFileServerService.getLastError()));
        } else status.setText(R.string.http_server_status_stopped);

        int port = active ? HttpFileServerService.getActivePort() : parsePortOrDefault();
        address.setText("http://" + currentAddress() + ":" + port);
        toggle.setText(active ? R.string.http_server_stop : R.string.http_server_start);
        portInput.setEnabled(!active);
        rootInput.setEnabled(!active);
        pinInput.setEnabled(!active);
        writableInput.setEnabled(!active);
        chooseRoot.setEnabled(!active);
        pinNew.setEnabled(!active);
        pinCopy.setEnabled(true);
        if (active) writableInput.setChecked(HttpFileServerService.isWritable());
        updateSecurityNote();
    }

    private void updateSecurityNote() {
        securityNote.setText(writableInput.isChecked()
                ? R.string.http_server_security_writable_note : R.string.http_server_security_note);
    }

    private int parsePortOrDefault() {
        try {
            return Integer.parseInt(portInput.getText().toString().trim());
        } catch (Exception ignored) {
            return HttpServerConfig.DEFAULT_PORT;
        }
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

    /** PIN copy marked sensitive so it stays out of clipboard history/preview. */
    private void copySensitive(String text) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        ClipData clip = ClipData.newPlainText("HTTP server PIN", text);
        if (Build.VERSION.SDK_INT >= 33) {
            PersistableBundle sensitive = new PersistableBundle();
            sensitive.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
            clip.getDescription().setExtras(sensitive);
        }
        clipboard.setPrimaryClip(clip);
        feedback(R.string.copied);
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
