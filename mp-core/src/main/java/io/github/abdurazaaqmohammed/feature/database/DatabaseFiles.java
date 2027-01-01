package io.github.abdurazaaqmohammed.feature.database;

import android.content.Context;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.domain.database.DatabaseTree;
import io.github.abdurazaaqmohammed.domain.database.DatabaseTreeHash;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;
import io.github.abdurazaaqmohammed.util.hash.Sha256;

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

    public static boolean isSymbolicLink(@Nullable File file) {
        return DatabaseTree.isSymbolicLink(file);
    }

    private static void rejectLinks(File root) throws IOException {
        DatabaseTree.rejectLinks(root);
    }

    private static String hashOf(File file) throws IOException {
        return DatabaseTreeHash.hashOf(file);
    }

    private static void verifyHash(File actual, String expectedHash) throws IOException {
        DatabaseTreeHash.verifyHash(actual, expectedHash);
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

    public static void recoverInterrupted(@Nullable File target) {
        DatabaseTree.recoverInterrupted(target);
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

    static void swapStagedTree(File staging, File target, File previous,
                               String expectedNewHash, @Nullable String originalHash)
            throws IOException {
        DatabaseTree.swapStagedTree(staging, target, previous, expectedNewHash, originalHash);
    }

    // ------------------------------------------------------------------ copy

    /** Moved to DatabaseTree (26.md row 14) */
    public static void copyTree(File source, File destination) throws IOException {
        DatabaseTree.copyTree(source, destination);
    }

    /** Moved to DatabaseTree (26.md row 16) */
    public static void deleteTree(@Nullable File file) {
        DatabaseTree.deleteTree(file);
    }

    // ------------------------------------------------------------------ hash

    /** Moved to DatabaseTreeHash (26.md row 17) */
    public static String sha256(File file) throws IOException {
        return Sha256.sha256(file);
    }

    /** Moved to DatabaseTreeHash (26.md row 18) */
    public static String sha256Tree(File dir) throws IOException {
        return DatabaseTreeHash.sha256Tree(dir);
    }

    /** Moved to DatabaseTree (26.md row 20) */
    public static long sizeOf(File dir) {
        return DatabaseTree.sizeOf(dir);
    }

}
