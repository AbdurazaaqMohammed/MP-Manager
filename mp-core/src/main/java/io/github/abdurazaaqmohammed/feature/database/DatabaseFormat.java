package io.github.abdurazaaqmohammed.feature.database;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/**
 * Content-first identification of the database formats MP Manager can open.
 *
 * <p>Only formats with a working engine are marked editable. Everything else
 * is still identified so the inspector can explain what the file is instead
 * of pretending it cannot be read.</p>
 */
public final class DatabaseFormat {

    public enum Kind {
        SQLITE("SQLite", "SQLite 3 database", true),
        SQLCIPHER("SQLCipher", "SQLCipher encrypted SQLite", true),
        H2("H2", "H2 embedded database (1.x file format)", true),
        REALM("Realm", "Realm mobile database", true),
        LEVELDB("LevelDB", "LevelDB key-value store", true),
        ROCKSDB("RocksDB", "RocksDB key-value store", true),
        SQLITE_WAL("SQLite WAL", "SQLite write-ahead log", false),
        SQLITE_JOURNAL("SQLite journal", "SQLite rollback journal", false),
        DUCKDB("DuckDB", "DuckDB database file", false),
        LITEDB("LiteDB", "LiteDB document store", false),
        BERKELEY_DB("Berkeley DB", "Berkeley DB / Oracle DB file", false),
        LMDB("LMDB", "LMDB / ObjectBox environment", false),
        COUCHBASE("Couchbase Lite", "Couchbase Lite database", false),
        UNKNOWN("Unknown", "Unrecognised database or data file", false);

        public final String label;
        public final String description;
        public final boolean editable;

        Kind(String label, String description, boolean editable) {
            this.label = label;
            this.description = description;
            this.editable = editable;
        }
    }

    public final Kind kind;
    public final File file;
    public final String detail;
    public final boolean directory;

    private DatabaseFormat(Kind kind, File file, String detail, boolean directory) {
        this.kind = kind;
        this.file = file;
        this.detail = detail;
        this.directory = directory;
    }

    public boolean editable() {
        return kind.editable;
    }

    public String label() {
        return kind.label;
    }

    public String description() {
        return kind.description;
    }

    // -------------------------------------------------------------- detection

    public static DatabaseFormat detect(File file) {
        if (file == null) return new DatabaseFormat(Kind.UNKNOWN, null, "No file", false);
        if (file.isDirectory()) return detectDirectory(file);
        String name = file.getName().toLowerCase(Locale.ROOT);

        if (name.endsWith("-wal")) {
            return new DatabaseFormat(Kind.SQLITE_WAL, file, "SQLite sidecar; open the main file", false);
        }
        if (name.endsWith("-journal") || name.endsWith("-shm")) {
            return new DatabaseFormat(Kind.SQLITE_JOURNAL, file, "SQLite sidecar; open the main file", false);
        }

        byte[] head = read(file, 64);
        if (head.length >= 16) {
            String ascii = new String(head, 0, 16, StandardCharsets.ISO_8859_1);
            if (ascii.equals("SQLite format 3\u0000")) {
                return new DatabaseFormat(Kind.SQLITE, file, "SQLite format 3", false);
            }
        }
        if (head.length >= 4 && head[0] == 'D' && head[1] == 'U'
                && head[2] == 'C' && head[3] == 'K') {
            return new DatabaseFormat(Kind.DUCKDB, file, "DuckDB signature", false);
        }
        if (startsWithAscii(head, "** This is a LiteDB file **")) {
            return new DatabaseFormat(Kind.LITEDB, file, "LiteDB header", false);
        }
        if (name.endsWith(".mv.db") || name.endsWith(".h2.db") || startsWithAscii(head, "H:2")) {
            return new DatabaseFormat(Kind.H2, file, "H2 store", false);
        }
        if (name.endsWith(".realm") || name.endsWith(".realm.management")) {
            return new DatabaseFormat(Kind.REALM, file, "Realm file", false);
        }
        if (looksLikeBerkeley(head)) {
            return new DatabaseFormat(Kind.BERKELEY_DB, file, "Berkeley DB magic", false);
        }
        if (name.endsWith(".db") || name.endsWith(".sqlite") || name.endsWith(".sqlite3")
                || name.endsWith(".db3") || name.endsWith(".sqlcipher")) {
            if (file.length() >= 512) {
                return new DatabaseFormat(Kind.SQLCIPHER, file,
                        "No plaintext SQLite header; SQLCipher candidates need a passphrase", false);
            }
        }
        return new DatabaseFormat(Kind.UNKNOWN, file, "No known database signature", false);
    }

    private static DatabaseFormat detectDirectory(File dir) {
        String[] children = dir.list();
        if (children == null) {
            return new DatabaseFormat(Kind.UNKNOWN, dir, "Directory cannot be listed", true);
        }
        boolean current = false;
        boolean manifest = false;
        boolean rocks = false;
        boolean lmdbData = false;
        boolean realm = false;
        for (String child : children) {
            String lower = child.toLowerCase(Locale.ROOT);
            if (lower.equals("current")) current = true;
            if (lower.startsWith("manifest-")) manifest = true;
            if (lower.startsWith("options-")) rocks = true;
            if (lower.equals("data.mdb")) lmdbData = true;
            if (lower.endsWith(".realm")) realm = true;
        }
        if (realm) {
            return new DatabaseFormat(Kind.REALM, dir, "Realm directory", true);
        }
        if (lmdbData) {
            return new DatabaseFormat(Kind.LMDB, dir,
                    "LMDB environment, used by ObjectBox and others", true);
        }
        if (current && manifest) {
            if (!rocks) {
                for (File child : dir.listFiles()) {
                    if (child == null || !child.isFile()) continue;
                    String lower = child.getName().toLowerCase(Locale.ROOT);
                    if (!lower.startsWith("manifest-")) continue;
                    byte[] head = read(child, 4096);
                    if (new String(head, StandardCharsets.ISO_8859_1).contains("rocksdb")) {
                        rocks = true;
                        break;
                    }
                }
            }
            Kind kind = rocks ? Kind.ROCKSDB : Kind.LEVELDB;
            return new DatabaseFormat(kind, dir, kind == Kind.ROCKSDB
                    ? "RocksDB manifest" : "LevelDB CURRENT/MANIFEST pair", true);
        }
        return new DatabaseFormat(Kind.UNKNOWN, dir, "Directory is not a known database", true);
    }

    private static boolean looksLikeBerkeley(byte[] head) {
        if (head.length < 16) return false;
        int at12 = (head[12] & 0xFF) | ((head[13] & 0xFF) << 8)
                | ((head[14] & 0xFF) << 16) | ((head[15] & 0xFF) << 24);
        return at12 == 0x00061561 || at12 == 0x00053162 || at12 == 0x00042253;
    }

    static boolean startsWithAscii(byte[] data, String prefix) {
        if (data.length < prefix.length()) return false;
        byte[] expected = prefix.getBytes(StandardCharsets.ISO_8859_1);
        return Arrays.equals(Arrays.copyOfRange(data, 0, expected.length), expected);
    }

    private static byte[] read(File file, int count) {
        byte[] out = new byte[0];
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[count];
            int read = in.read(buffer);
            if (read > 0) out = Arrays.copyOf(buffer, read);
        } catch (IOException ignored) {
        }
        return out;
    }
}
