package io.github.abdurazaaqmohammed.domain.network.lan;

import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;

/**
 * Port for LAN peer-to-peer transfer: receiver lifecycle, mDNS advertisement and
 * discovery, blocking client transfers, staging of picked documents, and validation.
 * Client and server start methods are blocking and belong on an IO worker.
 */
public interface LanTransferPort {

    // ------------------------------------------------------------------
    // Constants, permission, and device/folder helpers

    int defaultPort();

    String localNetworkPermissionName();

    boolean hasLocalNetworkAccess();

    /** Fresh random six-digit numeric session PIN. */
    String generateSessionPin();

    /** Short model-based device name used for advertisement and peer display. */
    String defaultDeviceName();

    String defaultSharedRootPath();

    String defaultIncomingDirPath();

    String defaultDownloadsDirPath();

    /** Ensures {@code path} is an existing directory (creating it when needed). */
    boolean ensureDirectory(String path);

    int parsePortOrDefault(String text, int fallback);

    boolean isValidPort(int port);

    /** Validates a peer target; errorField is "host", "port", or "pin". */
    ValidationResult validateTarget(String host, int port, String pin);

    /**
     * Parses manual "host:port" or "host" text using {@code defaultPort} when no port
     * is given or the port suffix is non-numeric.
     */
    LanTarget parseManualTarget(String addressText, String pin, int defaultPort);

    /** Strips path components/control characters from an incoming file name. */
    String safeName(String rawName);

    /** Destination file path inside a downloads directory using the sanitized share name. */
    String safeDownloadPath(String downloadsDirPath, String shareName);

    /** Comma-separated "http://ip:port" strings for local IPv4 interfaces, loopback fallback. */
    String localAddresses(int port);

    /** Keeps only readable regular files from a list of filesystem paths. */
    List<String> filterSendableFiles(List<String> paths);

    // ------------------------------------------------------------------
    // Document staging and display names (URIs passed as strings)

    /** Resolves the display name of a content/file URI string, or a safe fallback. */
    String displayName(String uriString);

    /** Copies a picked document into the shared-staging cache folder; returns its file path. */
    String stageSharedUri(String uriString) throws IOException;

    /** Copies a picked document into the outgoing-staging cache folder; returns its file path. */
    String stageOutgoingUri(String uriString) throws IOException;

    /** Generic cache staging helper with explicit staging subfolder and fallback name. */
    String stageUriToCache(String uriString, String cacheSubdirectory, String fallbackName)
            throws IOException;

    boolean deleteFile(String path);

    // ------------------------------------------------------------------
    // Client operations (blocking: call on an IO worker)

    LanPeerInfo info(String host, int port) throws IOException;

    LanPeerInfo info(String host, int port, LanTransferControl control) throws IOException;

    List<LanShare> shares(String host, int port, String pin) throws IOException;

    /**
     * Downloads a remote share to {@code destinationPath} using atomic, non-clobbering
     * publication. Returns the actual saved file path.
     */
    String download(String host, int port, String pin, LanShare share,
                    String destinationPath, LanProgressListener progress) throws IOException;

    LanUploadResult upload(String host, int port, String pin,
                           String filePath, LanProgressListener progress) throws IOException;

    LanUploadResult upload(String host, int port, String pin, String filePath,
                           LanProgressListener progress, LanTransferControl control) throws IOException;

    LanUploadResult uploadText(String host, int port, String pin, String name,
                               String text, LanProgressListener progress) throws IOException;

    LanTransferControl newTransferControl();

    /** True when a thrown error represents user cancellation rather than a failure. */
    boolean isTransferCancellation(Throwable error);

    // ------------------------------------------------------------------
    // Local receiver and mDNS registration/discovery

    LanReceiverSession createReceiver(String incomingDirPath, String deviceName,
                                      String pin, int port);

    /** Advertises a running LAN receiver over mDNS. */
    LanNsdRegistration advertise(String deviceName, int port);

    /** Starts browsing for LAN transfer peers; stop via the returned handle. */
    LanNsdRegistration discoverPeers(LanDiscoveryListener listener);
}
