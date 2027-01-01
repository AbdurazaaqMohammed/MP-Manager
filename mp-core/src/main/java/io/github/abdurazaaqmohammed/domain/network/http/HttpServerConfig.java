package io.github.abdurazaaqmohammed.domain.network.http;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Validated settings for the HTTP file server; writes require explicit opt-in. */
public final class HttpServerConfig {
    /** Default listening port; high enough to avoid privileged ports on every supported API level. */
    public static final int DEFAULT_PORT = 8090;

    public final int port;
    public final String pin;
    public final File root;
    public final boolean writable;

    public HttpServerConfig(int port, String pin, File root) {
        this(port, pin, root, false);
    }

    public HttpServerConfig(int port, String pin, File root, boolean writable) {
        if (port < 1024 || port > 65535) {
            throw new IllegalArgumentException("Choose a port from 1024 to 65535");
        }
        if (!isValidPin(pin)) {
            throw new IllegalArgumentException("Use a PIN of 4 to 12 digits");
        }
        if (!isValidRoot(root)) {
            throw new IllegalArgumentException("Choose an existing readable folder");
        }
        if (writable && !root.canWrite()) {
            throw new IllegalArgumentException("Choose a writable folder to allow changes");
        }
        try {
            this.root = root.getCanonicalFile();
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not resolve the shared folder", e);
        }
        this.port = port;
        this.pin = pin;
        this.writable = writable;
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

    /** Parsed from feature/httpserv/FileHttpServer.java:102-104. */
    public static void requireValidPort(int port) {
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("Choose a port from 1024 to 65535");
        }
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:804-808. */
    public static boolean pinMatches(String expected, String supplied) {
        if (supplied == null) return false;
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }
}
