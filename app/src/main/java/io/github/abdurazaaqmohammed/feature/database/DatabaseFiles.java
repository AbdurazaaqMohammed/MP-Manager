package io.github.abdurazaaqmohammed.feature.database;

import android.content.Context;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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

    /**
     * The filesystem operations the directory swap is built from. Production
     * uses {@link #REAL_OPS}; unit tests install a fake to inject rename,
     * copy and hash failures part-way through a save.
     */
    interface TreeOps {
        boolean rename(File from, File to);

        void copyFile(File from, File to) throws IOException;

        String sha256Tree(File dir) throws IOException;
    }

    static final TreeOps REAL_OPS = new TreeOps() {
        @Override
        public boolean rename(File from, File to) {
            return from.renameTo(to);
        }

        @Override
        public void copyFile(File from, File to) throws IOException {
            SqliteSave.copyFile(from, to);
        }

        @Override
        public String sha256Tree(File dir) throws IOException {
            return computeSha256Tree(dir);
        }
    };

    static volatile TreeOps ops = REAL_OPS;

    static boolean isSymbolicLink(@Nullable File file) {
        if (file == null) return false;
        try {
            return Files.isSymbolicLink(file.toPath());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static String canonical(File file) {
        try {
            return file.getCanonicalPath();
        } catch (IOException e) {
            return file.getAbsolutePath();
        }
    }

    /**
     * Rejects a tree containing a symbolic link, a directory cycle, or a
     * special file. Database folders are copies of plain files; following a
     * link could read, hash or delete content outside the folder.
     */
    private static void rejectLinks(File root) throws IOException {
        validateTree(root, new HashSet<>());
    }

    private static void validateTree(File file, Set<String> directoriesOnPath)
            throws IOException {
        if (isSymbolicLink(file)) {
            throw new IOException(
                    "Symbolic links are not supported inside a database folder: " + file);
        }
        if (file.isDirectory()) {
            String path = canonical(file);
            if (!directoriesOnPath.add(path)) {
                throw new IOException("Database folder contains a cycle at: " + file);
            }
            try {
                File[] children = file.listFiles();
                if (children == null) {
                    throw new IOException("Cannot read folder: " + file);
                }
                for (File child : children) validateTree(child, directoriesOnPath);
            } finally {
                directoriesOnPath.remove(path);
            }
        } else if (!file.isFile()) {
            throw new IOException("Unsupported special file in database folder: " + file);
        }
    }

    private static String hashOf(File file) throws IOException {
        return file.isDirectory() ? sha256Tree(file) : sha256(file);
    }

    private static void verifyHash(File actual, String expectedHash) throws IOException {
        String landed = hashOf(actual);
        if (!expectedHash.equalsIgnoreCase(landed)) {
            throw new IOException(
                    "Verification failed: the saved folder does not match the expected contents");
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
     *
     * <p>When both the target and the retained previous tree survive, the
     * staged tree still on disk says which side won: a target matching the
     * stage is a completed save, a target matching the previous tree is an
     * intact original, and anything else is a partial write that is replaced
     * with the previous tree. The previous tree is only deleted once the
     * target is proven to be one of those two complete states, or when no
     * stage remains (the landed tree then wins, as before).</p>
     */
    public static void recoverInterrupted(@Nullable File target) {
        if (target == null) return;
        File parent = target.getParentFile();
        if (parent == null) return;
        String name = target.getName();
        File staging = new File(parent, "." + name + ".mpsave");
        File previous = new File(parent, "." + name + ".mpold");
        File restore = new File(parent, "." + name + ".mprestore");
        if (!previous.exists() && !isSymbolicLink(previous)) {
            deleteTree(staging);
            deleteTree(restore);
            return;
        }
        if (!target.exists() && !isSymbolicLink(target)) {
            try {
                restorePrevious(previous, target, null);
            } catch (IOException | RuntimeException ignored) {
                // Remove any partial copy-back and keep the previous tree
                // for the next attempt; never leave a partial target next
                // to it, or a later recovery could not tell them apart.
                deleteTree(target);
            }
            deleteTree(staging);
            deleteTree(restore);
            return;
        }
        File stagedTree = staging.isDirectory() ? staging
                : restore.isDirectory() ? restore : null;
        if (stagedTree == null) {
            // No stage to compare against: the save landed and only the
            // cleanup of the previous tree was interrupted.
            deleteTree(previous);
            return;
        }
        try {
            String targetHash = hashOf(target);
            String previousHash = hashOf(previous);
            String stagedHash = hashOf(stagedTree);
            if (targetHash.equalsIgnoreCase(stagedHash)
                    || targetHash.equalsIgnoreCase(previousHash)) {
                deleteTree(previous);
            } else {
                // Partially written target: put the retained original back.
                try {
                    restorePrevious(previous, target, previousHash);
                } catch (IOException | RuntimeException ignored) {
                    deleteTree(target);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Cannot prove which tree is complete (for example a tree now
            // contains a link). Keep the previous tree and the stage so a
            // later attempt can decide instead of guessing.
            return;
        }
        deleteTree(staging);
        deleteTree(restore);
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
     * <p>The swap is transactional. The edited tree is fully copied to a
     * sibling staging folder and verified before the target is touched. The
     * original tree is then retained at {@code .mpold} — renamed aside, or
     * copied and verified there when rename is refused — and is only deleted
     * after the new tree has landed and verified. Any failure before that
     * point restores the retained original; when even the restore fails, the
     * previous tree is kept on disk (never deleted) for
     * {@link #recoverInterrupted} to retry. This holds with user backups
     * disabled: {@code .mpold} is a transient restore point, not a backup.</p>
     *
     * @param expectedFingerprint captured when the editor opened the folder
     */
    public static SaveResult saveDirectory(Context context, File workingDir, String originalPath,
                                           boolean backup, @Nullable String expectedFingerprint)
            throws IOException {
        if (workingDir == null || isSymbolicLink(workingDir) || !workingDir.isDirectory()) {
            throw new IOException("There is no edited database to save");
        }
        if (originalPath == null || originalPath.isEmpty()) {
            throw new IOException("The database has no original path");
        }
        File target = new File(originalPath);
        recoverInterrupted(target);
        File parent = target.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("The database folder is not available: " + target);
        }
        File staging = new File(parent, "." + target.getName() + ".mpsave");
        File previous = new File(parent, "." + target.getName() + ".mpold");
        if (previous.exists() || isSymbolicLink(previous)) {
            // recoverInterrupted could not put the retained original back.
            // Deleting it here would destroy the only intact copy.
            throw new IOException("An earlier save was interrupted and the previous folder"
                    + " could not be restored yet: " + previous
                    + ". Reopen the database to retry; nothing was overwritten.");
        }
        if (SqliteSave.isSameFile(workingDir, target)) {
            String hash = sha256Tree(workingDir);
            return new SaveResult(false, false, sizeOf(workingDir), hash);
        }
        if (isSymbolicLink(target)) {
            throw new IOException("Refusing to replace a symbolic link: " + target);
        }
        if (target.isDirectory()) rejectLinks(target);
        rejectLinks(workingDir);
        DatabaseFingerprint expected = DatabaseFingerprint.decode(expectedFingerprint);
        if (expected != null) expected.verify(target);

        File backupFile = null;
        if (backup && target.isDirectory()) {
            backupFile = DatabaseBackups.create(target, true);
        }

        String editedHash = sha256Tree(workingDir);
        String originalHash = !target.exists() ? null : hashOf(target);

        // Assemble and verify the new tree before the target is touched, so
        // a copy or hash failure here leaves the original exactly as it was.
        deleteTree(staging);
        try {
            copyTree(workingDir, staging);
            verifyHash(staging, editedHash);
        } catch (IOException e) {
            deleteTree(staging);
            throw e;
        }
        try {
            swapStagedTree(staging, target, previous, editedHash, originalHash);
        } catch (IOException e) {
            deleteTree(staging);
            throw e;
        }
        deleteTree(staging);

        return new SaveResult(true, backupFile != null, sizeOf(target), editedHash);
    }

    /**
     * Swaps a fully staged, verified tree into {@code target}, retaining the
     * original at {@code previous} until the landed tree verifies. On any
     * failure the retained original is restored; if that also fails the
     * previous tree is left in place and the target removed, so recovery can
     * retry instead of the original being lost.
     */
    static void swapStagedTree(File staging, File target, File previous,
                               String expectedNewHash, @Nullable String originalHash)
            throws IOException {
        if (isSymbolicLink(target)) {
            throw new IOException("Refusing to replace a symbolic link: " + target);
        }
        if (previous.exists() || isSymbolicLink(previous)) {
            throw new IOException("Previous folder already exists: " + previous);
        }
        if (!target.exists()) {
            if (ops.rename(staging, target)) {
                try {
                    verifyHash(target, expectedNewHash);
                } catch (IOException e) {
                    deleteTree(target);
                    throw e;
                }
                return;
            }
            try {
                copyTree(staging, target);
                verifyHash(target, expectedNewHash);
            } catch (IOException e) {
                deleteTree(target);
                throw e;
            }
            return;
        }
        if (ops.rename(target, previous)) {
            // The original is retained at previous until the new tree lands
            // and verifies.
            IOException failure = null;
            boolean landed = ops.rename(staging, target);
            if (!landed) {
                try {
                    copyTree(staging, target);
                    landed = true;
                } catch (IOException e) {
                    failure = e;
                }
            }
            if (landed && failure == null) {
                try {
                    verifyHash(target, expectedNewHash);
                } catch (IOException e) {
                    failure = e;
                }
            }
            if (failure == null) {
                deleteTree(previous);
                return;
            }
            rollbackOrThrow(previous, target, originalHash, failure);
            return;
        }
        // Rename is refused (bind mount, provider folder): snapshot the
        // original and verify the snapshot before replacing anything.
        try {
            snapshotOriginal(target, previous, originalHash);
        } catch (IOException e) {
            deleteTree(previous);
            throw e;
        }
        try {
            if (target.isDirectory()) {
                replaceContents(staging, target);
            } else {
                if (!target.delete()) {
                    throw new IOException("The original path is occupied and cannot be replaced");
                }
                copyTree(staging, target);
            }
            verifyHash(target, expectedNewHash);
        } catch (IOException failure) {
            rollbackOrThrow(previous, target, originalHash, failure);
            return;
        }
        deleteTree(previous);
    }

    private static void snapshotOriginal(File target, File previous,
                                         @Nullable String originalHash) throws IOException {
        if (target.isDirectory()) {
            copyTree(target, previous);
        } else {
            ops.copyFile(target, previous);
        }
        if (originalHash != null) verifyHash(previous, originalHash);
    }

    /**
     * Restores the folder retained at {@code previous} over {@code target}.
     * A copy-back is verified against the original hash before the retained
     * copy is deleted; a rename-back needs no re-read because the retained
     * folder already was the verified original.
     */
    private static void restorePrevious(File previous, File target,
                                        @Nullable String originalHash) throws IOException {
        if (!previous.exists() && !isSymbolicLink(previous)) {
            throw new IOException("Previous folder is missing: " + previous);
        }
        deleteTree(target);
        if (ops.rename(previous, target)) return;
        if (previous.isDirectory()) {
            copyTree(previous, target);
        } else if (isSymbolicLink(previous)) {
            throw new IOException("Refusing to restore a symbolic link: " + previous);
        } else {
            ops.copyFile(previous, target);
        }
        if (originalHash != null) verifyHash(target, originalHash);
        deleteTree(previous);
    }

    private static void rollbackOrThrow(File previous, File target,
                                        @Nullable String originalHash, IOException failure)
            throws IOException {
        try {
            restorePrevious(previous, target, originalHash);
        } catch (IOException rollbackFailure) {
            // Keep the retained original: remove the partial target so the
            // next recovery attempt can rename/copy it back into place.
            deleteTree(target);
            failure.addSuppressed(rollbackFailure);
            throw new IOException(failure.getMessage()
                    + " The previous folder was kept at " + previous
                    + " and was not deleted; reopening the database will restore it.", failure);
        }
        throw failure;
    }

    static void replaceContents(File source, File target) throws IOException {
        if (source == null || isSymbolicLink(source) || !source.isDirectory()) {
            throw new IOException("Source folder is not available: " + source);
        }
        if (isSymbolicLink(target)) {
            throw new IOException("Refusing to replace contents through a symbolic link: " + target);
        }
        // Validate both trees before anything is deleted, so discovering a
        // link cannot leave the target half-emptied.
        rejectLinks(source);
        if (target.isDirectory()) rejectLinks(target);
        File[] existing = target.listFiles();
        if (existing != null) {
            for (File child : existing) deleteTree(child);
        }
        if (!target.isDirectory() && !target.mkdirs() && !target.isDirectory()) {
            throw new IOException("Could not create " + target);
        }
        File[] children = source.listFiles();
        if (children == null) throw new IOException("The staged database is empty");
        for (File child : children) {
            File destination = new File(target, child.getName());
            if (child.isDirectory()) copyTree(child, destination);
            else ops.copyFile(child, destination);
        }
    }

    // ------------------------------------------------------------------ copy

    public static void copyTree(File source, File destination) throws IOException {
        if (source == null || isSymbolicLink(source) || !source.isDirectory()) {
            throw new IOException("Source folder is not available: " + source);
        }
        if (isSymbolicLink(destination)) {
            throw new IOException("Refusing to copy into a symbolic link: " + destination);
        }
        String sourcePath = canonical(source);
        String destinationPath = canonical(destination);
        if (destinationPath.equals(sourcePath)
                || destinationPath.startsWith(sourcePath + File.separator)) {
            throw new IOException("Destination is inside the source folder: " + destination);
        }
        // Reject links and cycles everywhere before creating or writing any
        // destination file, so a bad source cannot produce a partial copy
        // that reaches outside content.
        rejectLinks(source);
        if (!destination.isDirectory() && !destination.mkdirs() && !destination.isDirectory()) {
            throw new IOException("Could not create " + destination);
        }
        copyTreeContents(source, destination);
    }

    private static void copyTreeContents(File source, File destination) throws IOException {
        File[] children = source.listFiles();
        if (children == null) {
            throw new IOException("Cannot read folder: " + source);
        }
        for (File child : children) {
            if (isSymbolicLink(child)) {
                throw new IOException(
                        "Symbolic links are not supported inside a database folder: " + child);
            }
            File target = new File(destination, child.getName());
            if (child.isDirectory()) {
                if (!target.isDirectory() && !target.mkdirs() && !target.isDirectory()) {
                    throw new IOException("Could not create " + target);
                }
                copyTreeContents(child, target);
            } else if (child.isFile()) {
                ops.copyFile(child, target);
            } else {
                throw new IOException("Unsupported special file in database folder: " + child);
            }
        }
    }

    /**
     * Deletes a file or a whole tree; never throws. A symbolic link is
     * deleted as a link only: its target (and everything in it) is left
     * untouched, so a planted link cannot redirect deletion outside the
     * intended folder. Directory cycles are not descended into twice.
     */
    public static void deleteTree(@Nullable File file) {
        if (file == null) return;
        if (isSymbolicLink(file)) {
            deleteQuiet(file);
            return;
        }
        if (!file.exists()) return;
        deleteTree(file, new HashSet<>());
    }

    private static void deleteTree(File file, Set<String> directoriesOnPath) {
        if (isSymbolicLink(file)) {
            deleteQuiet(file);
            return;
        }
        if (file.isDirectory()) {
            String path = canonical(file);
            if (!directoriesOnPath.add(path)) return;
            try {
                File[] children = file.listFiles();
                if (children != null) {
                    for (File child : children) deleteTree(child, directoriesOnPath);
                }
            } finally {
                directoriesOnPath.remove(path);
            }
        }
        deleteQuiet(file);
    }

    private static void deleteQuiet(File file) {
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
        return ops.sha256Tree(dir);
    }

    private static String computeSha256Tree(File dir) throws IOException {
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
        return hex(digest.digest());
    }

    public static long sizeOf(File dir) {
        return sizeOf(dir, new HashSet<>());
    }

    private static long sizeOf(File file, Set<String> directoriesOnPath) {
        if (file == null || isSymbolicLink(file)) return 0L;
        if (file.isFile()) return file.length();
        if (!file.isDirectory()) return 0L;
        String path = canonical(file);
        if (!directoriesOnPath.add(path)) return 0L;
        long total = 0L;
        try {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) total += sizeOf(child, directoriesOnPath);
            }
        } finally {
            directoriesOnPath.remove(path);
        }
        return total;
    }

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
