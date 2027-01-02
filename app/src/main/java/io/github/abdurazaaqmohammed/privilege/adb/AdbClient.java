package io.github.abdurazaaqmohammed.privilege.adb;

import java.io.IOException;

/** The ADB operations that {@link AdbLink} needs. A test can supply a fake. */
public interface AdbClient {
    /** The daemon does not know this key: the user must pair again. */
    final class PairingRequired extends IOException {
        public PairingRequired(Throwable cause) {
            super("ADB pairing required", cause);
        }
    }

    /** Discovery found no Wireless debugging service on this device. */
    final class ServiceNotFound extends IOException {
        public ServiceNotFound(Throwable cause) {
            super("Wireless debugging service not found", cause);
        }
    }

    /**
     * @param port the pairing port from the system dialog, or 0 to discover it
     */
    void pair(int port, String code) throws IOException;

    /** Discovers the connect service and authenticates. */
    void connect() throws IOException;

    boolean isConnected();

    AdbChannel open(String destination) throws IOException;

    void disconnect();

    /** Deletes the key, so a later connection needs a new pairing. */
    void forgetIdentity();
}
