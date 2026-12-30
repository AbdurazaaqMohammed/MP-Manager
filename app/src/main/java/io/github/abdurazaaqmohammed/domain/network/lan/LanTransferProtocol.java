package io.github.abdurazaaqmohammed.domain.network.lan;

/** Wire constants for the MP Manager LAN transfer protocol, revision 1. */
public final class LanTransferProtocol {

    /** Bumped only when the request/response shapes change incompatibly. */
    public static final int VERSION = 1;

    /** mDNS/NSD service type advertised by peers. */
    public static final String SERVICE_TYPE = "_mpmanager._tcp.";

    /** Header carrying the pairing PIN on every authenticated request. */
    public static final String PIN_HEADER = "X-MP-Pin";

    /** Default listener port (matches LocalSend's well-known port). */
    public static final int DEFAULT_PORT = 53317;

    public static final String API_PREFIX = "/api/v1";

    /** Refuse uploads above this size instead of filling the device. */
    public static final long MAX_UPLOAD_BYTES = 8L * 1024 * 1024 * 1024;

    public static final int MAX_HEADER_BYTES = 16 * 1024;

    private LanTransferProtocol() {
    }
}
