package io.github.abdurazaaqmohammed.domain.network.lan;

import java.io.IOException;
import java.util.List;

/**
 * Lifecycle handle for a local PIN-guarded LAN receiver.
 * Owns only one server instance; never expose concrete server classes.
 */
public interface LanReceiverSession {

    void setListener(LanReceiverListener listener);

    /** Binds the socket and starts accepting. Blocking call: run on an IO worker. */
    void start() throws IOException;

    /** Nonblocking stop signal; call {@link #close()} on a worker to await teardown. */
    void requestStop();

    /** Cancels pending transfers and waits for in-flight publication to finish. */
    void close();

    boolean isRunning();

    /** Bound port, or -1 before the listener is bound. */
    int port();

    String pin();

    String deviceName();

    /** Adds a local regular file to the share list and returns its token entry. */
    LanSharedFile share(String filePath);

    void unshare(String token);

    List<LanSharedFile> shares();
}
