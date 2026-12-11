package io.github.abdurazaaqmohammed.feature.httpserv;

import java.io.File;

/** Validated settings for the read-only HTTP file server. */
public final class HttpServerConfig {
    /** Default listening port; high enough to avoid privileged ports on every supported API level. */
    public static final int DEFAULT_PORT = 8090;

    public final int port;
    public final String pin;
    public final File root;

    public HttpServerConfig(int port, String pin, File root) {
        if (port < 1024 || port > 65535) {
            throw new IllegalArgumentException("Choose a port from 1024 to 65535");
        }
        if (!isValidPin(pin)) {
            throw new IllegalArgumentException("Use a PIN of 4 to 12 digits");
        }
        if (!isValidRoot(root)) {
            throw new IllegalArgumentException("Choose an existing readable folder");
        }
        try {
            this.root = root.getCanonicalFile();
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not resolve the shared folder", e);
        }
        this.port = port;
        this.pin = pin;
    }

    public static boolean isValidPin(String pin) {
        if (pin == null || pin.length() < 4 || pin.length() > 12) return false;
        for (int i = 0; i < pin.length(); i++) {
            if (!Character.isDigit(pin.charAt(i))) return false;
        }
        return true;
    }

    public static boolean isValidRoot(File root) {
        return root != null && root.isDirectory() && root.canRead();
    }
}
