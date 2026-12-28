package io.github.abdurazaaqmohammed.data.network.http;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.security.SecureRandom;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.network.common.NetworkHostSupport;
import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;
import io.github.abdurazaaqmohammed.domain.network.http.HttpFileServerPort;
import io.github.abdurazaaqmohammed.domain.network.http.HttpServerSettings;
import io.github.abdurazaaqmohammed.domain.network.http.HttpServerStatus;
import io.github.abdurazaaqmohammed.feature.httpserv.HttpFileServerService;
import io.github.abdurazaaqmohammed.feature.httpserv.HttpServerConfig;

/** Delegating adapter for HTTP file server settings, validation, and service state. */
public final class HttpFileServerPortImpl implements HttpFileServerPort {
    private static final String PREFS = "http_server_settings";
    private static final String PREF_PORT = "port";
    private static final String PREF_PIN = "pin";
    private static final String PREF_ROOT = "root";

    private final Context appContext;
    private final NetworkHostSupport hosts = new NetworkHostSupport();
    private final SecureRandom random = new SecureRandom();

    public HttpFileServerPortImpl(Context context) {
        this.appContext = NetworkHostSupport.appContext(context);
    }

    @Override
    public int defaultPort() {
        return HttpServerConfig.DEFAULT_PORT;
    }

    @Override
    public HttpServerSettings loadSettings() {
        SharedPreferences prefs = prefs();
        int port = prefs.getInt(PREF_PORT, HttpServerConfig.DEFAULT_PORT);
        String root = prefs.getString(PREF_ROOT, defaultRootPath());
        String pin = prefs.getString(PREF_PIN, generatePin());
        return new HttpServerSettings(port, pin, root, false);
    }

    @Override
    public void saveSettings(HttpServerSettings settings) {
        if (settings == null) return;
        persist(settings.port(), settings.pin(),
                settings.rootPath() == null ? "" : settings.rootPath());
    }

    @Override
    public String defaultRootPath() {
        return hosts.defaultSubfolderPath(appContext, "HttpShared");
    }

    @Override
    public String generatePin() {
        return String.format(Locale.ROOT, "%04d", random.nextInt(10000));
    }

    @Override
    public HttpServerStatus status() {
        return new HttpServerStatus(
                HttpFileServerService.isActive(),
                HttpFileServerService.getState(),
                HttpFileServerService.getLastError(),
                HttpFileServerService.getActivePort(),
                HttpFileServerService.getActiveRoot(),
                HttpFileServerService.isWritable());
    }

    @Override
    public boolean isValidPort(int port) {
        return port >= 1024 && port <= 65535;
    }

    @Override
    public boolean isValidPin(String pin) {
        return HttpServerConfig.isValidPin(pin == null ? null : pin.trim());
    }

    @Override
    public boolean isValidRoot(String rootPath) {
        return HttpServerConfig.isValidRoot(
                rootPath == null ? null : new File(rootPath.trim()));
    }

    @Override
    public int parsePortOrDefault(String portText) {
        try {
            return Integer.parseInt(portText == null ? "" : portText.trim());
        } catch (Exception ignored) {
            return HttpServerConfig.DEFAULT_PORT;
        }
    }

    @Override
    public ValidationResult validate(HttpServerSettings settings) {
        if (settings == null) {
            return rootError(false);
        }
        if (!isValidPort(settings.port())) {
            return ValidationResult.error("port",
                    appContext.getString(R.string.http_server_port_invalid));
        }
        String pin = settings.pin() == null ? "" : settings.pin().trim();
        if (!HttpServerConfig.isValidPin(pin)) {
            return ValidationResult.error("pin",
                    appContext.getString(R.string.http_server_pin_invalid));
        }
        String rootPath = settings.rootPath() == null ? "" : settings.rootPath().trim();
        File root = new File(rootPath);
        if (!HttpServerConfig.isValidRoot(root)) {
            return rootError(false);
        }
        try {
            new HttpServerConfig(settings.port(), pin, root, settings.writable());
        } catch (IllegalArgumentException e) {
            return rootError(settings.writable());
        }
        return ValidationResult.ok();
    }

    @Override
    public ValidationResult validate(String portText, String pin, String rootPath, boolean writable) {
        Integer port = parseStrictPort(portText);
        if (port == null) {
            return ValidationResult.error("port",
                    appContext.getString(R.string.http_server_port_invalid));
        }
        return validate(new HttpServerSettings(port, pin, rootPath, writable));
    }

    @Override
    public ValidationResult start(HttpServerSettings settings) {
        ValidationResult checked = validate(settings);
        if (!checked.valid()) return checked;
        final HttpServerConfig config;
        try {
            String pin = settings.pin() == null ? "" : settings.pin().trim();
            String rootPath = settings.rootPath() == null ? "" : settings.rootPath().trim();
            config = new HttpServerConfig(settings.port(), pin, new File(rootPath), settings.writable());
        } catch (IllegalArgumentException e) {
            return rootError(settings.writable());
        }
        persist(config.port, config.pin, config.root.getAbsolutePath());
        ContextCompat.startForegroundService(appContext,
                HttpFileServerService.startIntent(appContext, config));
        return ValidationResult.ok();
    }

    @Override
    public ValidationResult start(String portText, String pin, String rootPath, boolean writable) {
        Integer port = parseStrictPort(portText);
        if (port == null) {
            return ValidationResult.error("port",
                    appContext.getString(R.string.http_server_port_invalid));
        }
        return start(new HttpServerSettings(port, pin, rootPath, writable));
    }

    @Override
    public void stop() {
        appContext.stopService(new Intent(appContext, HttpFileServerService.class));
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
        return "http://" + localAddress() + ":" + port;
    }

    private SharedPreferences prefs() {
        return appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private void persist(int port, String pin, String rootPath) {
        prefs().edit()
                .putInt(PREF_PORT, port)
                .putString(PREF_PIN, pin == null ? "" : pin)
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

    private ValidationResult rootError(boolean writable) {
        return ValidationResult.error("root", appContext.getString(writable
                ? R.string.http_server_root_writable_invalid
                : R.string.http_server_root_invalid));
    }
}
