package io.github.abdurazaaqmohammed.domain.network.http;

/** Runtime state and control of the HTTP file server service. */
public interface HttpFileServerRuntimePort {

    /** Returns the current server status snapshot. */
    HttpServerStatus status();

    /** Starts the foreground service for the given configuration. */
    void start(HttpServerConfig config);

    /** Stops the server service. */
    void stop();
}
