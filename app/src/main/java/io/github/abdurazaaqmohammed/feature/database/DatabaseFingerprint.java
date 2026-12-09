package io.github.abdurazaaqmohammed.feature.database;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;

/**
 * A cheap identity card for the database the editor started from.
 *
 * <p>Before a save replaces the original, the fingerprint is taken again. A
 * different size, modification time, layout or digest means something outside
 * this editor changed the file while it was open; the save is refused instead
 * of overwriting those changes. SQLite fingerprints fold the {@code -wal},
 * {@code -journal} and {@code -shm} sidecars in, because a committed WAL page
 * is part of the database even though the main file looks untouched.</p>
 */
public final class DatabaseFingerprint {

    private static final String VERSION = "fp1";
    private static final String[] SQLITE_SIDECARS = {"-wal", "-journal", "-shm"};

    public final long size;
    public final long modified;
    public final int files;
    public final String digest;
    public final boolean sqlite;
    public final boolean directory;

    private DatabaseFingerprint(long size, long modified, int files, String digest,
                                boolean sqlite, boolean directory) {
        this.size = size;
        this.modified = modified;
        this.files = files;
        this.digest = digest;
        this.sqlite = sqlite;
        this.directory = directory;
    }

    /** Fingerprints one plain file, or a whole directory tree. */
    public static DatabaseFingerprint capture(File target) throws IOException {
        if (target == null || !target.exists()) {
            throw new IOException("The database is no longer on disk");
        }
        if (target.isDirectory()) {
            return new DatabaseFingerprint(DatabaseFiles.sizeOf(target),
                    newestModified(target), countFiles(target),
                    DatabaseFiles.sha256Tree(target), false, true);
        }
        return new DatabaseFingerprint(target.length(), target.lastModified(), 1,
                DatabaseFiles.sha256(target), false, false);
    }

    /**
     * Fingerprints a SQLite database and every sidecar that exists right now.
     * Sidecar hashes are folded into {@link #digest}, so swapping in a new WAL
     * cannot hide behind an unchanged main file.
     */
    public static DatabaseFingerprint captureSqlite(File target) throws IOException {
        if (target == null || !target.isFile()) {
            throw new IOException("The database file is no longer on disk");
        }
        List<File> parts = new ArrayList<>();
        parts.add(target);
        for (String suffix : SQLITE_SIDECARS) {
            File sidecar = new File(target.getPath() + suffix);
            if (sidecar.isFile()) parts.add(sidecar);
        }
        MessageDigest digest = newDigest();
        long size = 0L;
        long modified = 0L;
        for (File part : parts) {
            size += part.length();
            if (part.lastModified() > modified) modified = part.lastModified();
            digest.update(relativeName(target, part).getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(SqliteSave.sha256(part).getBytes(StandardCharsets.US_ASCII));
            digest.update((byte) '\n');
        }
        return new DatabaseFingerprint(size, modified, parts.size(),
                hex(digest.digest()), true, false);
    }

    /** @throws MismatchException when anything about the file changed. */
    public void verify(File target) throws IOException {
        DatabaseFingerprint current = sqlite ? captureSqlite(target) : capture(target);
        if (!sameAs(current)) throw new MismatchException(this, current);
    }

    public boolean sameAs(@Nullable DatabaseFingerprint other) {
        return other != null
                && sqlite == other.sqlite
                && directory == other.directory
                && size == other.size
                && files == other.files
                && digest.equals(other.digest);
    }

    public String encode() {
        return VERSION + '|' + (sqlite ? 's' : directory ? 'd' : 'f') + '|'
                + size + '|' + modified + '|' + files + '|' + digest;
    }

    @Nullable
    public static DatabaseFingerprint decode(@Nullable String encoded) {
        if (encoded == null) return null;
        String[] parts = encoded.split("\\|", -1);
        if (parts.length != 6 || !VERSION.equals(parts[0])) return null;
        char mode = parts[1].isEmpty() ? 'f' : parts[1].charAt(0);
        try {
            return new DatabaseFingerprint(Long.parseLong(parts[2]),
                    Long.parseLong(parts[3]), Integer.parseInt(parts[4]), parts[5],
                    mode == 's', mode == 'd');
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Counts files only; empty directories do not change a database. */
    private static int countFiles(File dir) {
        int count = 0;
        File[] children = dir.listFiles();
        if (children == null) return 0;
        for (File child : children) {
            // Links count as one leaf and are never descended into, so a
            // cycle cannot recurse forever; sha256Tree rejects them anyway.
            if (DatabaseFiles.isSymbolicLink(child)) count++;
            else if (child.isDirectory()) count += countFiles(child);
            else if (child.isFile()) count++;
        }
        return count;
    }

    private static long newestModified(File dir) {
        long newest = dir.lastModified();
        File[] children = dir.listFiles();
        if (children == null) return newest;
        for (File child : children) {
            long value = DatabaseFiles.isSymbolicLink(child) || !child.isDirectory()
                    ? child.lastModified() : newestModified(child);
            if (value > newest) newest = value;
        }
        return newest;
    }

    private static String relativeName(File base, File part) {
        if (part.equals(base)) return base.getName();
        return base.getName() + part.getName().substring(base.getName().length());
    }

    private static MessageDigest newDigest() throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is unavailable on this device", e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        return out.toString();
    }

    /** The original changed after the editor opened it; do not overwrite it. */
    public static final class MismatchException extends IOException {
        public final DatabaseFingerprint expected;
        public final DatabaseFingerprint actual;

        MismatchException(DatabaseFingerprint expected, DatabaseFingerprint actual) {
            super("The database changed on disk after it was opened ("
                    + expected.size + " -> " + actual.size + " bytes). "
                    + "Reopen it to load the newer version; nothing was overwritten.");
            this.expected = expected;
            this.actual = actual;
        }
    }
}
