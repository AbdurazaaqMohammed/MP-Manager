package io.github.abdurazaaqmohammed.domain.network.sftp;

import java.io.File;

/** Runtime state and control of the SFTP server service. */
public interface SftpServerRuntimePort {

    /** Returns the current server status snapshot. */
    SftpServerStatus status();

    /** Returns true when the root needs a shared-storage confirmation. */
    boolean needsSharedRootConfirmation(File root);

    /** Records the user confirmation for a shared-storage root. */
    void markSharedRootConfirmed(File root);

    /** Starts the foreground service for the given configuration. */
    void start(SftpServerConfig config);

    /** Stops the server service. */
    void stop();
}
