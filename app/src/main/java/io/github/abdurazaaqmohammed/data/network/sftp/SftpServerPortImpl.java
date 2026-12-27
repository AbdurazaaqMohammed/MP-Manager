package io.github.abdurazaaqmohammed.data.network.sftp;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.network.common.NetworkHostSupport;
import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerPort;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerSettings;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerStatus;
import io.github.abdurazaaqmohammed.feature.files.network.SftpServerConfig;
import io.github.abdurazaaqmohammed.feature.files.network.SftpServerService;

/** Delegating adapter for SFTP server settings, shared-root confirmation, and service state. */
public final class SftpServerPortImpl implements SftpServerPort {
    private static final String PREFS = "sftp_server_settings";
    private static final String PREF_PORT = "port";
    private static final String PREF_USERNAME = "username";
    private static final String PREF_ROOT = "root";
    private static final int DEFAULT_PORT = 2222;
    private static final String DEFAULT_USERNAME = "mpmanager";

    private final Context appContext;
    private final NetworkHostSupport hosts = new NetworkHostSupport();

    public SftpServerPortImpl(Context context) {
        this.appContext = NetworkHostSupport.appContext(context);
    }

    @Override
    public int defaultPort() {
        return DEFAULT_PORT;
    }

    @Override
    public String defaultUsername() {
        return DEFAULT_USERNAME;
    }

    @Override
    public SftpServerSettings loadSettings() {
        SharedPreferences prefs = prefs();
        int port = prefs.getInt(PREF_PORT, DEFAULT_PORT);
        String root = prefs.getString(PREF_ROOT, defaultRootPath());
        String username = prefs.getString(PREF_USERNAME, DEFAULT_USERNAME);
        return new SftpServerSettings(port, username, "", root);
    }

    @Override
    public void saveSettings(SftpServerSettings settings) {
        if (settings == null) return;
        persist(settings.port(), settings.username(),
                settings.rootPath() == null ? "" : settings.rootPath());
    }

    @Override
    public String defaultRootPath() {
        return hosts.defaultSubfolderPath(appContext, "SftpShared");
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
    public boolean isValidPort(int port) {
        return port >= 1024 && port <= 65535;
    }

    @Override
    public boolean isValidUsername(String username) {
        return SftpServerConfig.isValidUsername(username == null ? null : username.trim());
    }

    @Override
    public boolean isValidPassword(String password) {
        return SftpServerConfig.isValidPassword(password);
    }

    @Override
    public boolean isValidRoot(String rootPath) {
        return SftpServerConfig.isValidRoot(
                rootPath == null ? null : new File(rootPath.trim()));
    }

    @Override
    public int parsePortOrDefault(String portText) {
        try {
            return Integer.parseInt(portText == null ? "" : portText.trim());
        } catch (Exception ignored) {
            return DEFAULT_PORT;
        }
    }

    @Override
    public ValidationResult validate(SftpServerSettings settings) {
        if (settings == null) return rootError();
        if (!isValidPort(settings.port())) {
            return ValidationResult.error("port",
                    appContext.getString(R.string.sftp_server_port_invalid));
        }
        String username = settings.username() == null ? "" : settings.username().trim();
        if (!SftpServerConfig.isValidUsername(username)) {
            return ValidationResult.error("username",
                    appContext.getString(R.string.sftp_server_username_invalid));
        }
        if (!SftpServerConfig.isValidPassword(settings.password())) {
            return ValidationResult.error("password",
                    appContext.getString(R.string.sftp_server_password_invalid));
        }
        String rootPath = settings.rootPath() == null ? "" : settings.rootPath().trim();
        if (!SftpServerConfig.isValidRoot(new File(rootPath))) {
            return rootError();
        }
        try {
            new SftpServerConfig(settings.port(), username, settings.password(), new File(rootPath));
        } catch (IllegalArgumentException e) {
            return rootError();
        }
        return ValidationResult.ok();
    }

    @Override
    public ValidationResult validate(String portText, String username, String password,
                                     String rootPath) {
        Integer port = parseStrictPort(portText);
        if (port == null) {
            return ValidationResult.error("port",
                    appContext.getString(R.string.sftp_server_port_invalid));
        }
        return validate(new SftpServerSettings(port, username, password, rootPath));
    }

    @Override
    public boolean needsSharedRootConfirmation(String rootPath) {
        if (rootPath == null || rootPath.trim().isEmpty()) return false;
        return SftpServerService.needsSharedRootConfirmation(
                appContext, new File(rootPath.trim()));
    }

    @Override
    public void markSharedRootConfirmed(String rootPath) {
        if (rootPath == null || rootPath.trim().isEmpty()) return;
        SftpServerService.markSharedRootConfirmed(appContext, new File(rootPath.trim()));
    }

    @Override
    public ValidationResult start(SftpServerSettings settings) {
        ValidationResult checked = validate(settings);
        if (!checked.valid()) return checked;
        final SftpServerConfig config;
        try {
            String username = settings.username() == null ? "" : settings.username().trim();
            String rootPath = settings.rootPath() == null ? "" : settings.rootPath().trim();
            config = new SftpServerConfig(settings.port(), username, settings.password(),
                    new File(rootPath));
        } catch (IllegalArgumentException e) {
            return rootError();
        }
        if (SftpServerService.needsSharedRootConfirmation(appContext, config.root)) {
            return ValidationResult.error("shared_root",
                    appContext.getString(R.string.sftp_server_share_all_message));
        }
        persist(config.port, config.username, config.root.getAbsolutePath());
        ContextCompat.startForegroundService(appContext,
                SftpServerService.startIntent(appContext, config));
        return ValidationResult.ok();
    }

    @Override
    public ValidationResult start(String portText, String username, String password,
                                  String rootPath) {
        Integer port = parseStrictPort(portText);
        if (port == null) {
            return ValidationResult.error("port",
                    appContext.getString(R.string.sftp_server_port_invalid));
        }
        return start(new SftpServerSettings(port, username, password, rootPath));
    }

    @Override
    public void stop() {
        appContext.stopService(new Intent(appContext, SftpServerService.class));
    }

    @Override
    public boolean needsLocalNetworkPermission() {
        return Build.VERSION.SDK_INT >= 37
                && ContextCompat.checkSelfPermission(appContext, localNetworkPermissionName())
                != PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public boolean needsNotificationPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(appContext, notificationPermissionName())
                != PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public String localNetworkPermissionName() {
        return Manifest.permission.ACCESS_LOCAL_NETWORK;
    }

    @Override
    public String notificationPermissionName() {
        return Manifest.permission.POST_NOTIFICATIONS;
    }

    @Override
    public String localAddress() {
        return hosts.localIpv4Address(appContext);
    }

    @Override
    public String serverUrl(int port) {
        return "sftp://" + localAddress() + ":" + port;
    }

    private SharedPreferences prefs() {
        return appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private void persist(int port, String username, String rootPath) {
        prefs().edit()
                .putInt(PREF_PORT, port)
                .putString(PREF_USERNAME, username == null ? "" : username)
                .putString(PREF_ROOT, rootPath == null ? "" : rootPath)
                .apply();
    }

    private Integer parseStrictPort(String portText) {
        try {
            int port = Integer.parseInt(portText == null ? "" : portText.trim());
            return isValidPort(port) ? port : null;
        } catch (Exception e) {
            return null;
        }
    }

    private ValidationResult rootError() {
        return ValidationResult.error("root",
                appContext.getString(R.string.sftp_server_root_invalid));
    }
}
