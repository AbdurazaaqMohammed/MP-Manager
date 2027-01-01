package io.github.abdurazaaqmohammed.domain.network.common;

import java.io.IOException;
import java.util.List;

/**
 * Port for saved remote connection records, protocol metadata, form validation,
 * sidebar pins, local-network permission checks, and network service discovery.
 */
public interface NetworkConnectionPort {

    // ------------------------------------------------------------------
    // Protocol registry metadata

    /** Registered non-FTP protocol ids in display order. */
    List<String> protocolIds();

    /**
     * Localized metadata for a registered protocol, or null when {@code protocolId}
     * is not registered. Label, address hint, and help text are ready to display.
     */
    NetworkProtocolInfo protocolInfo(String protocolId);

    // ------------------------------------------------------------------
    // Profile validation and normalization

    /**
     * Validates and normalizes a non-FTP profile. On success, updates {@code profile.name}
     * if the backend filled a default name and returns {@link ValidationResult#ok()}.
     * On failure, {@code errorField} is one of "address", "username", "password",
     * "hostKey", or "key", and {@code message} is display-ready.
     */
    ValidationResult validateNetworkProfile(NetworkConnectionProfile profile);

    /** Canonical connection address for a valid profile; throws IllegalArgumentException otherwise. */
    String canonicalAddress(NetworkConnectionProfile profile);

    boolean sameEndpoint(NetworkConnectionProfile first, NetworkConnectionProfile second);

    /**
     * Normalizes an OpenSSH SHA-256 or legacy MD5 host-key fingerprint.
     * Throws IllegalArgumentException when malformed.
     */
    String normalizeFingerprint(String rawFingerprint);

    /**
     * Canonical pinned fingerprint for display, falling back to the trimmed stored
     * value when stored data is corrupt so the user can inspect and replace it.
     */
    String pinnedFingerprintForDisplay(NetworkConnectionProfile profile);

    /**
     * Normalized pin-scoping key from address, optional port text (null means SFTP default 22),
     * and exact account name.
     */
    String pinEndpointKey(String rawAddress, String portText, String username);

    /** Validates an FTP form host and port (1 to 65535); errorField is "port" or "address". */
    ValidationResult validateFtpEndpoint(String host, int port);

    /** Trimmed profile name, or "host:port" when blank. */
    String defaultFtpProfileName(String name, String host, int port);

    /** Builds an "ftp://host:port/" URI string; throws IllegalArgumentException on invalid input. */
    String ftpConnectionUri(String host, int port);

    /** Localized FTP security option labels in security-type index order. */
    List<String> ftpSecurityOptions();

    /** Security-type index matching a label, or 0 when unmatched. */
    int ftpSecurityIndexOf(String label);

    /** Label for a security-type index clamped into the options range, or "" when empty. */
    String ftpSecurityLabel(int securityType);

    // ------------------------------------------------------------------
    // Saved connection records and pins

    /** Loads all saved non-FTP connection profiles. Call off the main thread. */
    List<NetworkConnectionProfile> loadNetworkProfiles() throws IOException;

    /**
     * Persists a non-FTP connection profile (honoring {@code profile.previousName})
     * and adds or removes its sidebar pin according to {@code pinSidebar}.
     * Call off the main thread.
     */
    void saveNetworkProfile(NetworkConnectionProfile profile, boolean pinSidebar) throws IOException;

    /** Deletes a saved non-FTP connection profile and its sidebar pin. */
    void deleteNetworkProfile(String protocol, String name) throws IOException;

    /** Deletes all saved non-FTP connection profiles and their sidebar pins. */
    void clearNetworkProfiles() throws IOException;

    boolean isPinned(String pinId);

    void setPinned(String pinId, boolean pinned);

    // ------------------------------------------------------------------
    // Local network permission

    String localNetworkPermissionName();

    boolean hasLocalNetworkPermission();

    /**
     * True when connecting to {@code address} (a URI string) requires local-network access.
     * Performs hostname resolution; call off the main thread.
     */
    boolean requiresLocalNetworkPermission(String address) throws IOException;

    // ------------------------------------------------------------------
    // Network service discovery

    /** Creates an unstarted discovery session. Call {@link NetworkDiscoverySession#start()} to begin. */
    NetworkDiscoverySession createDiscovery(NetworkDiscoveryListener listener);

    /** Stable deduplication key for a discovered profile. */
    String discoveryEndpointKey(NetworkConnectionProfile profile);
}
