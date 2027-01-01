package io.github.abdurazaaqmohammed.feature.sqlite;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Header checks shared by the router, the editor and backup code. */
public final class SqliteFormat {

    public static final String MAGIC = "SQLite format 3\u0000";

    private SqliteFormat() {
    }

    /** True when the file starts with the 16-byte SQLite header. */
    public static boolean isPlain(File file) {
        if (file == null || !file.isFile() || file.length() < 16) return false;
        byte[] header = new byte[16];
        try (InputStream in = new FileInputStream(file)) {
            if (in.read(header) != 16) return false;
        } catch (IOException e) {
            return false;
        }
        return new String(header, StandardCharsets.ISO_8859_1).equals(MAGIC);
    }

    /**
     * Encrypted SQLite files have no plaintext magic. A non-empty file with a
     * SQLite-looking name or an unknown 16-byte header is a SQLCipher
     * candidate; the editor asks for a passphrase before opening it.
     */
    public static boolean looksEncrypted(File file) {
        if (file == null || !file.isFile() || file.length() < 512) return false;
        if (isPlain(file)) return false;
        String name = file.getName().toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".db") || name.endsWith(".sqlite") || name.endsWith(".sqlite3")
                || name.endsWith(".db3") || name.endsWith(".sqlcipher");
    }
}
