package io.github.abdurazaaqmohammed.ui.network.http;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PersistableBundle;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.StringRes;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;
import io.github.abdurazaaqmohammed.domain.network.http.HttpFileServerPort;
import io.github.abdurazaaqmohammed.domain.network.http.HttpServerSettings;
import io.github.abdurazaaqmohammed.domain.network.http.HttpServerStatus;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;

/** Configuration panel for the HTTP file server, read-only until explicitly enabled. */
public final class HttpFileServerActivity extends BaseActivity {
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
    private final HttpFileServerPort serverPort = ServiceLocator.get().netHttpFileServerPort();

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

        HttpServerSettings settings = serverPort.loadSettings();
        portInput.setText(String.valueOf(settings.port()));
        rootInput.setText(settings.rootPath());
        pinInput.setText(settings.pin());
        HttpServerStatus initial = serverPort.status();
        if (initial.active()) {
            portInput.setText(String.valueOf(initial.activePort()));
            rootInput.setText(initial.activeRoot());
            writableInput.setChecked(initial.writable());
        }
        address.setOnClickListener(v -> copy(address.getText().toString()));
        chooseRoot.setOnClickListener(v -> showRootPicker());
        pinCopy.setOnClickListener(v -> {
            String pin = pinInput.getText().toString().trim();
            if (!pin.isEmpty()) copySensitive(pin);
        });
        pinNew.setOnClickListener(v -> {
            pinInput.setText(serverPort.generatePin());
            pinInput.setError(null);
            feedback(R.string.http_server_pin_regenerated);
        });
        toggle.setOnClickListener(v -> {
            if (serverPort.status().active()) {
                serverPort.stop();
                feedback(R.string.http_server_stopped_toast);
            } else {
                requestStartPermissions();
            }
            refreshStatus();
        });
    }

    private void requestStartPermissions() {
        if (serverPort.needsLocalNetworkPermission()) {
            localNetworkPermission.launch(serverPort.localNetworkPermissionName());
            return;
        }
        if (serverPort.needsNotificationPermission()) {
            notificationPermission.launch(serverPort.notificationPermissionName());
            return;
        }
        startServerFromForm();
    }

    private void startServerFromForm() {
        ValidationResult result = serverPort.start(
                portInput.getText().toString(),
                pinInput.getText().toString(),
                rootInput.getText().toString(),
                writableInput.isChecked());
        if (!result.valid()) {
            EditText target = "port".equals(result.errorField()) ? portInput
                    : "pin".equals(result.errorField()) ? pinInput : rootInput;
            target.setError(result.message());
            target.requestFocus();
            return;
        }
        // Startup is reported asynchronously through the service state, so the
        // screen never claims success before the listener is bound.
        refreshStatus();
    }

    private File defaultRoot() {
        return new File(serverPort.defaultRootPath());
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

    private void refreshStatus() {
        HttpServerStatus snapshot = serverPort.status();
        boolean active = snapshot.active();
        String currentState = snapshot.state();
        if ("starting".equals(currentState)) status.setText(R.string.http_server_status_starting);
        else if ("running".equals(currentState)) status.setText(snapshot.writable()
                ? R.string.http_server_status_writable : R.string.http_server_status_running);
        else if ("stopping".equals(currentState)) status.setText(R.string.http_server_status_stopping);
        else if ("error".equals(currentState)) {
            status.setText(getString(R.string.http_server_status_error, snapshot.lastError()));
        } else status.setText(R.string.http_server_status_stopped);

        int port = active ? snapshot.activePort() : parsePortOrDefault();
        address.setText(serverPort.serverUrl(port));
        toggle.setText(active ? R.string.http_server_stop : R.string.http_server_start);
        portInput.setEnabled(!active);
        rootInput.setEnabled(!active);
        pinInput.setEnabled(!active);
        writableInput.setEnabled(!active);
        chooseRoot.setEnabled(!active);
        pinNew.setEnabled(!active);
        pinCopy.setEnabled(true);
        if (active) writableInput.setChecked(snapshot.writable());
        updateSecurityNote();
    }

    private void updateSecurityNote() {
        securityNote.setText(writableInput.isChecked()
                ? R.string.http_server_security_writable_note : R.string.http_server_security_note);
    }

    private int parsePortOrDefault() {
        return serverPort.parsePortOrDefault(portInput.getText().toString());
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
