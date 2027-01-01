package io.github.abdurazaaqmohammed.feature.files.network;

import io.github.abdurazaaqmohammed.domain.network.common.RemoteClient;
import java.io.IOException;

/**
 * One remote-filesystem protocol the connection editor and profile store can
 * handle.
 *
 * <p>Built-ins are WebDAV, SMB and SFTP; {@link NetworkProtocolRegistry} owns
 * the ordered set. A protocol implementation is stateless: every method takes
 * the {@link NetworkProfile} it should act on, so one instance serves all
 * profiles.
 *
 * <p>The connection editor renders a generic form (name, address, username,
 * password, remember/pin) for any registered protocol and pulls its label,
 * address hint and help text from this descriptor. Protocols that need extra
 * fields still need editor work; the registry only guarantees validation and
 * connection dispatch reach them.
 */
public interface NetworkProtocol {

    /** Stable identifier stored in {@link NetworkProfile#protocol}. */
    String id();

    /** String resource used as the editor tab label. */
    int labelRes();

    /** Stable resource entry name that {@link #labelRes()} resolves. */
    String labelResName();

    /** String resource used as the address field hint. */
    int addressHintRes();

    /** Stable resource entry name that {@link #addressHintRes()} resolves. */
    String addressHintResName();

    /** Optional string resource with formatting help; 0 hides the help line. */
    default int helpRes() {
        return 0;
    }

    /** Stable resource entry name that {@link #helpRes()} resolves. Return null to hide the help line. */
    default String helpResName() {
        return null;
    }

    /** True when the profile may carry an SSH host-key pin. */
    default boolean supportsHostKeyPin() {
        return false;
    }

    /**
     * Validates {@code profile} and throws {@link IllegalArgumentException}
     * with a user-facing message. Implementations must not mutate the profile.
     */
    void validate(NetworkProfile profile);

    /** Opens a client for an already validated profile. */
    RemoteClient connect(NetworkProfile profile) throws IOException;

    /** Stable identity for pinning and duplicate detection. */
    String canonicalAddress(NetworkProfile profile);
}
