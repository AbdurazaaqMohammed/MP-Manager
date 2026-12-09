package io.github.abdurazaaqmohammed.feature.database;

import android.content.Context;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;

/**
 * File and directory plumbing shared by every database editor.
 *
 * <p>Single-file engines (SQLite, H2, Realm) use {@link #saveFile}; directory
 * engines (LevelDB, RocksDB) use {@link #saveDirectory}. Both always stage the
 * edited copy next to the target, replace it through a rename where possible,
 * and re-read the bytes afterwards to prove the save landed. The original is
 * backed up once, before it is touched, when the user has backups enabled.</p>
 */
public final class DatabaseFiles {

    private static final int BUFFER = 64 * 1024;

    private DatabaseFiles() {
    }

    public static final class SaveResult {
        /** False when the working copy already was the original file. */
        public final boolean copied;
        public final boolean backupCreated;
        public final long bytes;
        public final String sha256;

        public SaveResult(boolean copied, boolean backupCreated, long bytes, String sha256) {
            this.copied = copied;
            this.backupCreated = backupCreated;
            this.bytes = bytes;
            this.sha256 = sha256;
        }
    }

    // --------------------------------------------------------------- changing

    /** Saves one edited database file back over its original path. */
    public static SaveResult saveFile(Context context, File workingCopy, String originalPath,
                                      boolean backup) throws IOException {
        return saveFile(context, workingCopy, originalPath, backup, null);
    }

    /**
     * Saves one edited database file back over its original path.
     *
     * @param expectedFingerprint encoded fingerprint captured when the editor
     *                            opened the original; when it does not match,
     *                            an outside change is never overwritten
     */
    public static SaveResult saveFile(Context context, File workingCopy, String originalPath,
                                      boolean backup, @Nullable String expectedFingerprint)
            throws IOException {
        File target = originalPath == null ? null : new File(originalPath);
        if (target != null) {
            recoverInterrupted(target);
            DatabaseFingerprint expected = DatabaseFingerprint.decode(expectedFingerprint);
            if (expected != null) expected.verify(target);
        }
        SqliteSave.SaveResult result = SqliteSave.save(context, workingCopy, originalPath, backup);
        return new SaveResult(result.copied, result.backupCreated, result.bytes, result.sha256);
    }

    /**
     * Removes an interrupted save and puts the previous tree back when the
     * database disappeared between the two swaps. Safe to call on every open.
     */
    public static void recoverInterrupted(@Nullable File target) {
        if (target == null) return;
        File parent = target.getParentFile();
        if (parent == null) return;
        String name = target.getName();
        File staging = new File(parent, "." + name + ".mpsave");
        File previous = new File(parent, "." + name + ".mpold");
        File restore = new File(parent, "." + name + ".mprestore");
        deleteTree(restore);
        if (previous.exists()) {
            if (!target.exists()) {
                //noinspection ResultOfMethodCallIgnored
                previous.renameTo(target);
            } else {
                deleteTree(previous);
            }
        }
        deleteTree(staging);
    }

    /**
     * Saves an edited database directory back over its original path.
     *
     * <p>The new tree is assembled in a sibling staging directory and swapped
     * in with two renames. If the rename is refused (bind mount, provider
     * folder), the staged files are copied in individually and the staging
     * directory is removed.</p>
     */
    public static SaveResult saveDirectory(Context context, File workingDir, String originalPath,
                                           boolean backup) throws IOException {
        return saveDirectory(context, workingDir, originalPath, backup, null);
    }

    /**
     * Saves an edited database directory back over its original path.
     *
     * @param expectedFingerprint captured when the editor opened the folder
     */
    public static SaveResult saveDirectory(Context context, File workingDir, String originalPath,
                                           boolean backup, @Nullable String expectedFingerprint)
            throws IOException {
        if (workingDir == null || !workingDir.isDirectory()) {
            throw new IOException("There is no edited database to save");
        }
        if (originalPath == null || originalPath.isEmpty()) {
            throw new IOException("The database has no original path");
        }
        File target = new File(originalPath);
        recoverInterrupted(target);
        if (SqliteSave.isSameFile(workingDir, target)) {
            String hash = sha256Tree(workingDir);
            return new SaveResult(false, false, sizeOf(workingDir), hash);
        }
        DatabaseFingerprint expected = DatabaseFingerprint.decode(expectedFingerprint);
        if (expected != null) expected.verify(target);
        File parent = target.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("The database folder is not available: " + target);
        }

        File backupFile = null;
        if (backup && target.isDirectory()) {
            backupFile = DatabaseBackups.create(target, true);
        }

        String editedHash = sha256Tree(workingDir);
        File staging = new File(parent, "." + target.getName() + ".mpsave");
        File previous = new File(parent, "." + target.getName() + ".mpold");
        deleteTree(staging);
        deleteTree(previous);
        try {
            copyTree(workingDir, staging);
            if (target.isDirectory()) {
                if (!target.renameTo(previous)) {
                    // Could not move the old tree aside: replace contents in place.
                    replaceContents(staging, target);
                } else if (!staging.renameTo(target)) {
                    replaceContents(staging, target);
                }
            } else {
                if (target.exists() && !target.delete()) {
                    throw new IOException("The original path is occupied and cannot be replaced");
                }
                if (!staging.renameTo(target)) {
                    copyTree(staging, target);
                }
            }
            String landed = sha256Tree(target);
            if (!editedHash.equalsIgnoreCase(landed)) {
                throw new IOException("Verification failed: the saved folder does not match the edits");
            }
        } catch (IOException e) {
            // Roll back to the restore point so a failed swap cannot leave a
            // half-written database behind.
            deleteTree(staging);
            if (previous.isDirectory() && !target.exists()) {
                //noinspection ResultOfMethodCallIgnored
                previous.renameTo(target);
            } else if (backupFile != null) {
                try {
                    DatabaseBackups.restore(backupFile, target, true);
                } catch (IOException ignored) {
                }
            }
            throw e;
        } finally {
            deleteTree(staging);
            deleteTree(previous);
        }

        return new SaveResult(true, backupFile != null, sizeOf(target), editedHash);
    }

    static void replaceContents(File source, File target) throws IOException {
        File[] existing = target.listFiles();
        if (existing != null) {
            for (File child : existing) deleteTree(child);
        }
        File[] children = source.listFiles();
        if (children == null) throw new IOException("The staged database is empty");
        for (File child : children) {
            File destination = new File(target, child.getName());
            if (child.isDirectory()) copyTree(child, destination);
            else SqliteSave.copyFile(child, destination);
        }
    }

    // ------------------------------------------------------------------ copy

    public static void copyTree(File source, File destination) throws IOException {
        if (source == null || !source.isDirectory()) {
            throw new IOException("Source folder is not available: " + source);
        }
        if (!destination.isDirectory() && !destination.mkdirs() && !destination.isDirectory()) {
            throw new IOException("Could not create " + destination);
        }
        File[] children = source.listFiles();
        if (children == null) return;
        for (File child : children) {
            File target = new File(destination, child.getName());
            if (child.isDirectory()) copyTree(child, target);
            else if (child.isFile()) SqliteSave.copyFile(child, target);
        }
    }

    /** Deletes a file or a whole tree; never throws. */
    public static void deleteTree(@Nullable File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        try {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ hash

    /** SHA-256 of one file. */
    public static String sha256(File file) throws IOException {
        return SqliteSave.sha256(file);
    }

    /**
     * SHA-256 over a directory listing: relative paths sorted, each file's own
     * digest folded in. Two trees compare equal only when names and bytes
     * match, which is what a verified save needs.
     */
    public static String sha256Tree(File dir) throws IOException {
        if (dir == null || !dir.isDirectory()) {
            throw new IOException("Not a directory: " + dir);
        }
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
        return hex(digest.digest());
    }

    public static long sizeOf(File dir) {
        if (dir == null) return 0L;
        if (dir.isFile()) return dir.length();
        long total = 0L;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) total += sizeOf(child);
        }
        return total;
    }

    private static void collectFiles(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) collectFiles(child, out);
            else if (child.isFile()) out.add(child);
        }
    }

    private static String relativePath(File root, File file) {
        String base = root.getAbsolutePath();
        String path = file.getAbsolutePath();
        if (path.startsWith(base)) {
            path = path.substring(base.length());
            while (path.startsWith(File.separator)) path = path.substring(1);
        }
        return path.replace(File.separatorChar, '/');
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
        for (byte b : bytes) {
            out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ misc

    /** Sorts file names so pickers and listings are deterministic. */
    public static File[] childrenSorted(File dir) {
        File[] children = dir == null ? null : dir.listFiles();
        if (children == null) return new File[0];
        Arrays.sort(children, Comparator
                .comparing((File f) -> !f.isDirectory())
                .thenComparing(f -> f.getName().toLowerCase(Locale.ROOT)));
        return children;
    }

    /** Copies a stream into a file; used by import dialogs. */
    public static void writeStream(InputStream in, File destination) throws IOException {
        try (FileOutputStream out = new FileOutputStream(destination)) {
            byte[] buffer = new byte[BUFFER];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            out.flush();
            out.getFD().sync();
        }
    }
}
