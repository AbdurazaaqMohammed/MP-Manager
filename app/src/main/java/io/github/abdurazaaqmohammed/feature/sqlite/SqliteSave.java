package io.github.abdurazaaqmohammed.feature.sqlite;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

/**
 * Write-back for the database editor.
 *
 * <p>The editor always works on a copy: either the original file when the app
 * can write it, or a staged copy under the cache. This class moves that copy
 * onto the original path and proves the bytes arrived: after the write the
 * destination is hashed and compared with the edited copy. A mismatch is
 * reported as a failure instead of pretending the save worked.</p>
 *
 * <p>Convention: the caller checkpoints WAL pages and closes the database
 * before calling {@link #save}. Copying while SQLite still holds the file open
 * can miss pages that live in the -wal sidecar.</p>
 */
public final class SqliteSave {

    private static final int BUFFER = 64 * 1024;
    private static final String[] SIDECAR_SUFFIXES = {"-wal", "-shm", "-journal"};

    private SqliteSave() {
    }

    public static final class SaveResult {
        public final boolean copied;
        public final boolean backupCreated;
        public final long bytes;
        public final String sha256;

        SaveResult(boolean copied, boolean backupCreated, long bytes, String sha256) {
            this.copied = copied;
            this.backupCreated = backupCreated;
            this.bytes = bytes;
            this.sha256 = sha256;
        }
    }

    /**
     * Creates {@code <original>.bak} once, before the destination is touched.
     * Returns true when this call created it.
     */
    public static boolean ensureBackup(Context context, String originalPath, boolean enabled) {
        if (!enabled || originalPath == null || originalPath.isEmpty()) return false;
        String bakPath = originalPath + ".bak";

        File original = new File(originalPath);
        if (original.isFile() && original.canRead()) {
            File bak = new File(bakPath);
            if (bak.exists()) return false;
            try {
                copyFile(original, bak);
                for (String suffix : SIDECAR_SUFFIXES) {
                    copySidecar(originalPath, suffix, bakPath + suffix);
                }
                // Fold WAL pages into the backup so the .bak file can be
                // restored on its own, without hidden sidecars.
                if (checkpointBackup(bak)) {
                    for (String suffix : SIDECAR_SUFFIXES) {
                        deleteQuiet(new File(bakPath + suffix));
                    }
                }
                //noinspection ResultOfMethodCallIgnored
                bak.setLastModified(original.lastModified());
                return true;
            } catch (Exception ignored) {
                deleteQuiet(bak);
                return false;
            }
        }

        try {
            if (!PrivilegeManager.Files.fileOpsOn(context)) return false;
            if (!PrivilegeManager.Files.exists(context, originalPath)) return false;
            if (PrivilegeManager.Files.exists(context, bakPath)) return false;
            PrivilegeManager.Files.copyFile(context, originalPath, bakPath, true);
            PrivilegeManager.Files.preserveTime(context, originalPath, bakPath);
            copyElevatedSidecar(context, originalPath, "-wal", bakPath + "-wal");
            copyElevatedSidecar(context, originalPath, "-shm", bakPath + "-shm");
            copyElevatedSidecar(context, originalPath, "-journal", bakPath + "-journal");
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * Merges a copied WAL into the copied database and removes its sidecars.
     * Returns false when the backup cannot be opened; the sidecar pair is then
     * left intact and remains a faithful copy of the original.
     */
    private static boolean checkpointBackup(File backup) {
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(backup.getPath(), null,
                    SQLiteDatabase.OPEN_READWRITE);
            db.execSQL("PRAGMA wal_checkpoint(TRUNCATE)");
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (db != null) {
                try {
                    db.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static void copySidecar(String sourceBase, String suffix, String dest) {
        File sidecar = new File(sourceBase + suffix);
        if (!sidecar.isFile()) return;
        try {
            copyFile(sidecar, new File(dest));
        } catch (Exception ignored) {
        }
    }

    private static void copyElevatedSidecar(Context context, String sourceBase, String suffix,
                                            String dest) {
        try {
            String source = sourceBase + suffix;
            if (PrivilegeManager.Files.exists(context, source)) {
                PrivilegeManager.Files.copyFile(context, source, dest, true);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Writes the edited copy to its original path, verifies the bytes on disk,
     * and cleans up the copy's WAL sidecars.
     */
    public static SaveResult save(Context context, File workingCopy, String originalPath,
                                  boolean backupEnabled) throws IOException {
        if (workingCopy == null || !workingCopy.isFile()) {
            throw new IOException("There is no edited database to save");
        }
        if (originalPath == null || originalPath.isEmpty()) {
            throw new IOException("The database has no original path");
        }
        File target = new File(originalPath);
        boolean sameFile = isSameFile(workingCopy, target);
        boolean backupCreated = ensureBackup(context, originalPath, backupEnabled);
        String editedHash = sha256(workingCopy);
        long bytes = workingCopy.length();

        if (sameFile) {
            // Edits already landed in the original file. A checkpoint ran
            // before the database was closed, so the bytes on disk are final.
            deleteSidecars(workingCopy);
            return new SaveResult(false, backupCreated, bytes, editedHash);
        }

        boolean direct = canWriteDirect(target);
        if (direct) {
            deleteQuiet(sidecar(target, "-wal"));
            deleteQuiet(sidecar(target, "-shm"));
            deleteQuiet(sidecar(target, "-journal"));
            atomicCopy(workingCopy, target);
        } else {
            deleteTargetSidecars(context, originalPath);
            PrivilegeManager.Staging.writeBack(context, workingCopy, originalPath);
        }

        String verifiedHash = direct
                ? sha256(target)
                : hashOriginalThroughStaging(context, originalPath);
        if (!editedHash.equalsIgnoreCase(verifiedHash)) {
            throw new IOException(
                    "Verification failed: the bytes on disk do not match the edited database");
        }

        deleteSidecars(workingCopy);
        // A checkpointed backup can leave an empty journal behind after the
        // helper connection closes; remove it once all SQLite work is done.
        deleteEmptySidecars(new File(originalPath + ".bak"));
        return new SaveResult(true, backupCreated, bytes, editedHash);
    }

    private static String hashOriginalThroughStaging(Context context, String originalPath)
            throws IOException {
        File staged = PrivilegeManager.Files.stageForRead(context, originalPath);
        try {
            return sha256(staged);
        } finally {
            deleteQuiet(staged);
        }
    }

    private static void deleteTargetSidecars(Context context, String originalPath) {
        for (String suffix : SIDECAR_SUFFIXES) {
            try {
                PrivilegeManager.Files.delete(context, originalPath + suffix, true);
            } catch (Exception ignored) {
            }
        }
    }

    /** True when the destination can be replaced with plain java.io. */
    public static boolean canWriteDirect(File target) {
        if (target == null) return false;
        File parent = target.getParentFile();
        if (target.exists()) return target.isFile() && target.canWrite();
        return parent != null && parent.isDirectory() && parent.canWrite();
    }

    public static boolean isSameFile(File a, @Nullable File b) {
        if (a == null || b == null) return false;
        try {
            return a.getCanonicalPath().equals(b.getCanonicalPath());
        } catch (IOException e) {
            return a.getAbsolutePath().equals(b.getAbsolutePath());
        }
    }

    /** Copies a file into place through a sibling temp file and a rename. */
    public static void atomicCopy(File source, File destination) throws IOException {
        File dir = destination.getParentFile();
        if (dir == null || !dir.isDirectory()) {
            throw new IOException("Destination folder is not available: " + destination);
        }
        File temp = new File(dir, "." + destination.getName() + ".mpsave");
        try {
            deleteQuiet(temp);
            copyFile(source, temp);
            if (!temp.renameTo(destination)) {
                // Some providers/bind mounts refuse rename across handles.
                // Fall back to an in-place stream copy and remove the temp.
                copyFile(temp, destination);
            }
        } finally {
            deleteQuiet(temp);
        }
    }

    /** Streaming copy with an fsync so a rename cannot expose partial bytes. */
    public static void copyFile(File source, File destination) throws IOException {
        try (FileInputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(destination)) {
            byte[] buffer = new byte[BUFFER];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
            out.flush();
            out.getFD().sync();
        }
    }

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
        return hex(digest.digest());
    }

    static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        }
        return out.toString();
    }

    /** Removes a working database together with every sidecar SQLite may leave. */
    public static void deleteWorkingCopy(@Nullable File database) {
        if (database == null) return;
        deleteSidecars(database);
        deleteQuiet(database);
    }

    private static void deleteSidecars(File database) {
        for (String suffix : SIDECAR_SUFFIXES) {
            deleteQuiet(sidecar(database, suffix));
        }
    }

    private static void deleteEmptySidecars(File database) {
        for (String suffix : SIDECAR_SUFFIXES) {
            File sidecar = sidecar(database, suffix);
            if (sidecar.isFile() && sidecar.length() == 0) deleteQuiet(sidecar);
        }
    }

    public static void deleteQuiet(@Nullable File file) {
        if (file == null) return;
        try {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        } catch (Exception ignored) {
        }
    }

    private static File sidecar(File database, String suffix) {
        return new File(database.getPath() + suffix);
    }
}
