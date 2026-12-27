package io.github.abdurazaaqmohammed.ui.network.sftp;

import android.os.Bundle;
import android.text.ClipboardManager;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerPort;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerSettings;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerStatus;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/** Configuration panel for the user-started SFTP server. */
public final class SftpServerActivity extends BaseActivity {
    private final SftpServerPort sftpPort = ServiceLocator.get().netSftpServerPort();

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

        SftpServerSettings saved = sftpPort.loadSettings();
        portInput.setText(String.valueOf(saved.port()));
        rootInput.setText(saved.rootPath());
        usernameInput.setText(saved.username());
        SftpServerStatus current = sftpPort.status();
        if (current.active()) {
            portInput.setText(String.valueOf(current.activePort()));
            rootInput.setText(current.activeRoot());
            usernameInput.setText(current.activeUsername());
        }
        address.setOnClickListener(v -> copy(address.getText().toString()));
        toggle.setOnClickListener(v -> {
            if (sftpPort.status().active()) {
                sftpPort.stop();
                feedback(R.string.sftp_server_stopped_toast);
            } else {
                requestStartPermissions();
            }
            refreshStatus();
        });
    }

    private void requestStartPermissions() {
        if (sftpPort.needsLocalNetworkPermission()) {
            localNetworkPermission.launch(sftpPort.localNetworkPermissionName());
            return;
        }
        if (sftpPort.needsNotificationPermission()) {
            notificationPermission.launch(sftpPort.notificationPermissionName());
            return;
        }
        startServerFromForm();
    }

    private void startServerFromForm() {
        final String portText = portInput.getText().toString().trim();
        final String username = usernameInput.getText().toString().trim();
        final String password = passwordInput.getText().toString();
        final String rootPath = rootInput.getText().toString().trim();

        ValidationResult checked = sftpPort.validate(portText, username, password, rootPath);
        if (!checked.valid()) {
            showValidationError(checked);
            return;
        }
        final SftpServerSettings settings = new SftpServerSettings(
                sftpPort.parsePortOrDefault(portText), username, password, rootPath);
        if (sftpPort.needsSharedRootConfirmation(settings.rootPath())) {
            applyChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.sftp_server_share_all_title)
                    .setMessage(R.string.sftp_server_share_all_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.sftp_server_continue, (dialog, which) -> {
                        sftpPort.markSharedRootConfirmed(settings.rootPath());
                        startServer(settings);
                    })));
            return;
        }
        startServer(settings);
    }

    private void showValidationError(ValidationResult result) {
        String field = result.errorField();
        EditText target;
        if ("port".equals(field)) target = portInput;
        else if ("username".equals(field)) target = usernameInput;
        else if ("password".equals(field)) target = passwordInput;
        else if ("root".equals(field)) target = rootInput;
        else {
            feedback(result.message());
            return;
        }
        target.setError(result.message());
        target.requestFocus();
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

    private void startServer(SftpServerSettings settings) {
        ValidationResult started = sftpPort.start(settings);
        if (!started.valid()) {
            showValidationError(started);
            refreshStatus();
            return;
        }
        passwordInput.setError(null);
        passwordInput.setText(""); // The password is held only by the running service, never saved in preferences.
        // Actual startup is reported asynchronously via the service state/notification,
        // which refreshStatus() reflects. Do not claim success before the server is running.
        refreshStatus();
    }

    private void refreshStatus() {
        SftpServerStatus snapshot = sftpPort.status();
        boolean active = snapshot.active();
        String state = snapshot.state();
        if ("starting".equals(state)) status.setText(R.string.sftp_server_status_starting);
        else if ("running".equals(state)) status.setText(R.string.sftp_server_status_running);
        else if ("stopping".equals(state)) status.setText(R.string.sftp_server_status_stopping);
        else if ("error".equals(state)) status.setText(getString(R.string.sftp_server_status_error,
                snapshot.lastError()));
        else status.setText(R.string.sftp_server_status_stopped);

        int port = active ? snapshot.activePort() : parsePortOrDefault();
        address.setText(sftpPort.serverUrl(port));
        toggle.setText(active ? R.string.sftp_server_stop : R.string.sftp_server_start);
        portInput.setEnabled(!active);
        rootInput.setEnabled(!active);
        usernameInput.setEnabled(!active);
        passwordInput.setEnabled(!active);
        if (active && passwordInput.length() > 0) passwordInput.setText("");
    }

    private int parsePortOrDefault() {
        return sftpPort.parsePortOrDefault(portInput.getText().toString());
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
