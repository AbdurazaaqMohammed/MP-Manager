package io.github.abdurazaaqmohammed.domain.network.http;

import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;

/**
 * Port for configuring, starting, stopping, and observing the HTTP file server.
 * UI starts or stops the server through this port or sends its own service Intent;
 * signatures never expose runtime context or network socket types.
 */
public interface HttpFileServerPort {

    int defaultPort();

    /** Saved settings; when never saved, uses default port, default root path, and a fresh PIN. */
    HttpServerSettings loadSettings();

    /** Persists port, PIN, and root path (never transient runtime-only state). */
    void saveSettings(HttpServerSettings settings);

    /** Default shared root directory path; creates the folder when missing. */
    String defaultRootPath();

    /** Fresh random four-digit numeric PIN. */
    String generatePin();

    /** Current service runtime state, active port/root, and writable flag. */
    HttpServerStatus status();

    boolean isValidPort(int port);

    boolean isValidPin(String pin);

    boolean isValidRoot(String rootPath);

    /** Parses trimmed port text or returns the default port on malformed text. */
    int parsePortOrDefault(String portText);

    /**
     * Validates settings without starting anything.
     * Error fields: "port", "pin", or "root". Messages are localized.
     */
    ValidationResult validate(HttpServerSettings settings);

    /** Validates text-typed port and other fields without starting anything. */
    ValidationResult validate(String portText, String pin, String rootPath, boolean writable);

    /**
     * Validates, persists settings, and asks the system to start the HTTP foreground server.
     * Does not block until the listener binds; poll {@link #status()} for startup progress.
     */
    ValidationResult start(HttpServerSettings settings);

    /** Text-port convenience overload of {@link #start(HttpServerSettings)}. */
    ValidationResult start(String portText, String pin, String rootPath, boolean writable);

    /** Stops the running HTTP file server service. */
    void stop();

    boolean needsLocalNetworkPermission();

    boolean needsNotificationPermission();

    String localNetworkPermissionName();

    String notificationPermissionName();

    /** Best-effort local IPv4 address (site-local interface, Wi-Fi fallback, then loopback). */
    String localAddress();

    /** Display URL "http://<localAddress>:<port>". */
    String serverUrl(int port);
}
