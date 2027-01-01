package io.github.abdurazaaqmohammed.domain.network.sftp;

import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;

/** Port for configuring, starting, stopping, and observing the embedded SFTP server. */
public interface SftpServerPort {

    int defaultPort();

    String defaultUsername();

    /** Saved port, username, and root path; password is always returned as "". */
    SftpServerSettings loadSettings();

    /** Persists port, username, and root path. Never persists the password. */
    void saveSettings(SftpServerSettings settings);

    /** Default shared root directory path; creates the folder when missing. */
    String defaultRootPath();

    SftpServerStatus status();

    boolean isValidPort(int port);

    boolean isValidUsername(String username);

    boolean isValidPassword(String password);

    boolean isValidRoot(String rootPath);

    int parsePortOrDefault(String portText);

    /**
     * Validates settings without starting anything.
     * Error fields: "port", "username", "password", or "root". Messages are localized.
     */
    ValidationResult validate(SftpServerSettings settings);

    ValidationResult validate(String portText, String username, String password, String rootPath);

    /** True when sharing {@code rootPath} exposes device-shared storage and needs user confirmation. */
    boolean needsSharedRootConfirmation(String rootPath);

    /** Records that the user accepted the shared-storage warning for {@code rootPath}. */
    void markSharedRootConfirmed(String rootPath);

    /**
     * Validates, persists non-secret settings, and asks the system to start the SFTP server.
     * If shared-root confirmation is still pending for the root, returns an invalid result
     * with {@code errorField} equal to "shared_root" and never bypasses the confirmation.
     * On success the password is only handed to the running service.
     */
    ValidationResult start(SftpServerSettings settings);

    ValidationResult start(String portText, String username, String password, String rootPath);

    void stop();

    boolean needsLocalNetworkPermission();

    boolean needsNotificationPermission();

    String localNetworkPermissionName();

    String notificationPermissionName();

    String localAddress();

    /** Display URL "sftp://<localAddress>:<port>". */
    String serverUrl(int port);
}
