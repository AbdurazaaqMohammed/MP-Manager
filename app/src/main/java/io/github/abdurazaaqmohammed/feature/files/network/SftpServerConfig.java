package io.github.abdurazaaqmohammed.feature.files.network;

import java.io.File;

/** Validated settings for the embedded, password-authenticated SFTP server. */
public final class SftpServerConfig {
    public final int port;
    public final String username;
    public final String password;
    public final File root;

    public SftpServerConfig(int port, String username, String password, File root) {
        if (port < 1024 || port > 65535) {
            throw new IllegalArgumentException("Choose a port from 1024 to 65535");
        }
        if (!isValidUsername(username)) {
            throw new IllegalArgumentException("Enter a username of up to 64 characters without spaces");
        }
        if (!isValidPassword(password)) {
            throw new IllegalArgumentException("Use a password at least 12 characters long");
        }
        if (!isValidRoot(root)) {
            throw new IllegalArgumentException("Choose an existing readable and writable folder");
        }
        try {
            this.root = root.getCanonicalFile();
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not resolve the shared folder", e);
        }
        this.port = port;
        this.username = username;
        this.password = password;
    }

    public static boolean isValidUsername(String username) {
        return username != null && !username.isBlank() && username.length() <= 64
                && username.chars().noneMatch(Character::isWhitespace);
    }

    public static boolean isValidPassword(String password) {
        return password != null && password.length() >= 12;
    }

    public static boolean isValidRoot(File root) {
        return root != null && root.isDirectory() && root.canRead() && root.canWrite();
    }
}
