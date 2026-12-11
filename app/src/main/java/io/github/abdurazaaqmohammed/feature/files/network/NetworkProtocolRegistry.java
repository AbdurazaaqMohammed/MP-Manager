package io.github.abdurazaaqmohammed.feature.files.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ordered registry of remote protocols. WebDAV, SMB, SFTP and S3 are registered at
 * class-load time; additional protocols can call {@link #register} before the
 * connection editor opens and become selectable tabs and valid profile
 * targets.
 *
 * <p>Registration is keyed by {@link NetworkProtocol#id()}. Duplicate ids are
 * rejected so a late plugin cannot silently shadow a built-in. Reads are
 * snapshot copies, which keeps iteration safe if a plugin registers while the
 * UI is populating.
 */
public final class NetworkProtocolRegistry {

    private static final Map<String, NetworkProtocol> PROTOCOLS = new LinkedHashMap<>();

    static {
        register(new WebDavNetworkProtocol());
        register(new SmbNetworkProtocol());
        register(new SftpNetworkProtocol());
        register(new io.github.abdurazaaqmohammed.feature.files.network.s3.S3NetworkProtocol());
    }

    private NetworkProtocolRegistry() {
    }

    /** Adds a protocol. The id must be unique and non-empty. */
    public static synchronized void register(NetworkProtocol protocol) {
        if (protocol == null) throw new IllegalArgumentException("Protocol is required");
        String id = protocol.id();
        if (id == null || id.trim().isEmpty())
            throw new IllegalArgumentException("Protocol id is required");
        if (PROTOCOLS.containsKey(id))
            throw new IllegalArgumentException("Protocol already registered: " + id);
        PROTOCOLS.put(id, protocol);
    }

    /** Returns the protocol with {@code id}, or {@code null} when unknown. */
    public static synchronized NetworkProtocol get(String id) {
        return id == null ? null : PROTOCOLS.get(id);
    }

    /** Returns the protocol with {@code id} or throws the editor's usual message. */
    public static NetworkProtocol require(String id) {
        NetworkProtocol protocol = get(id);
        if (protocol == null) throw new IllegalArgumentException("Unknown network protocol");
        return protocol;
    }

    /** Registered ids in display order. */
    public static synchronized List<String> ids() {
        return Collections.unmodifiableList(new ArrayList<>(PROTOCOLS.keySet()));
    }

    /** Registered protocols in display order. */
    public static synchronized List<NetworkProtocol> all() {
        return Collections.unmodifiableList(new ArrayList<>(PROTOCOLS.values()));
    }
}
