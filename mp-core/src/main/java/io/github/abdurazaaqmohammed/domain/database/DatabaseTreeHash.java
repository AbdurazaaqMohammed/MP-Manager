package io.github.abdurazaaqmohammed.domain.database;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import io.github.abdurazaaqmohammed.util.hash.HashUtil;

import static io.github.abdurazaaqmohammed.domain.database.DatabaseTree.BUFFER;
import static io.github.abdurazaaqmohammed.domain.database.DatabaseTree.isSymbolicLink;
import static io.github.abdurazaaqmohammed.domain.database.DatabaseTree.rejectLinks;

/**
 * Hash helpers for the transactional database folder save.
 *
 * <p>Extracted verbatim from feature/database/DatabaseFiles.java (origin
 * lines 140-150; cards/26.md row 5).</p>
 */
public final class DatabaseTreeHash {

    private DatabaseTreeHash() {
    }

    // NOTE: hashOf calls sha256Tree and sha256. Cards/26.md rows 17 and 18
    // move both methods into this class.
    public static String hashOf(File file) throws IOException {
        return file.isDirectory() ? sha256Tree(file) : sha256(file);
    }

    public static void verifyHash(File actual, String expectedHash) throws IOException {
        String landed = hashOf(actual);
        if (!expectedHash.equalsIgnoreCase(landed)) {
            throw new IOException(
                    "Verification failed: the saved folder does not match the expected contents");
        }
    }

    /**
     * SHA-256 of one file.
     *
     * <p>Moved from DatabaseFiles.java:605-607 (26.md row 17). Body mirrors
     * feature/sqlite/SqliteSave.java:282-296 verbatim; the domain cannot
     * import feature.sqlite.</p>
     */
    public static String sha256(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is unavailable on this device", e);
        }
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[BUFFER];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
        }
        return HashUtil.toHex(digest.digest());
    }

    /**
     * SHA-256 over a directory listing: relative paths sorted, each file's own
     * digest folded in. Two trees compare equal only when names and bytes
     * match, which is what a verified save needs.
     *
     * <p>Moved from DatabaseFiles.java:614-616 (26.md row 18).</p>
     */
    public static String sha256Tree(File dir) throws IOException {
        return DatabaseTree.ops.sha256Tree(dir);
    }

    /**
     * Moved from DatabaseFiles.java:618-641 (26.md row 19). REAL_OPS.sha256Tree
     * target.
     */
    static String computeSha256Tree(File dir) throws IOException {
        if (dir == null || isSymbolicLink(dir) || !dir.isDirectory()) {
            throw new IOException("Not a directory: " + dir);
        }
        rejectLinks(dir);
        MessageDigest digest = newDigest();
        List<File> files = new ArrayList<>();
        collectFiles(dir, files);
        files.sort(Comparator.comparing(f -> relativePath(dir, f), String.CASE_INSENSITIVE_ORDER));
        for (File file : files) {
            String path = relativePath(dir, file);
            digest.update(path.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update((byte) (file.length() & 0xff));
            digest.update((byte) ((file.length() >> 8) & 0xff));
            try (InputStream in = new FileInputStream(file)) {
                byte[] buffer = new byte[BUFFER];
                int read;
                while ((read = in.read(buffer)) > 0) digest.update(buffer, 0, read);
            }
            digest.update((byte) 0);
        }
        return HashUtil.toHex(digest.digest());
    }

    /**
     * Moved from DatabaseFiles.java:665-678 (26.md row 21).
     */
    private static void collectFiles(File dir, List<File> out) throws IOException {
        File[] children = dir.listFiles();
        if (children == null) {
            throw new IOException("Cannot read folder: " + dir);
        }
        for (File child : children) {
            if (isSymbolicLink(child)) {
                throw new IOException(
                        "Symbolic links are not supported inside a database folder: " + child);
            }
            if (child.isDirectory()) collectFiles(child, out);
            else if (child.isFile()) out.add(child);
        }
    }

    /**
     * Moved from DatabaseFiles.java:680-688 (26.md row 22).
     */
    private static String relativePath(File root, File file) {
        String base = root.getAbsolutePath();
        String path = file.getAbsolutePath();
        if (path.startsWith(base)) {
            path = path.substring(base.length());
            while (path.startsWith(File.separator)) path = path.substring(1);
        }
        return path.replace(File.separatorChar, '/');
    }

    /**
     * Moved from DatabaseFiles.java:690-696 (26.md row 23).
     */
    private static MessageDigest newDigest() throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is unavailable on this device", e);
        }
    }
}