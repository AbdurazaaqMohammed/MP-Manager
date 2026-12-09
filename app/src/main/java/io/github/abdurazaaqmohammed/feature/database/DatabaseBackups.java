package io.github.abdurazaaqmohammed.feature.database;

import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;

/**
 * Versioned restore points for database files and directories.
 *
 * <p>The first backup uses the familiar {@code <name>.bak} name. Later saves
 * add timestamped {@code <name>.bak-20261209-143000} snapshots, and only the
 * newest few are kept. SQLite backups copy the main file with its WAL and
 * journal first, then fold the WAL in when the backup opens, so a restore
 * point is self-contained. Encrypted files keep their sidecars because a
 * plain checkpoint cannot open them.</p>
 */
public final class DatabaseBackups {

    public static final int KEEP = 4;
    private static final String SUFFIX = ".bak";

    private DatabaseBackups() {
    }

    /** Creates a restore point and prunes older ones. Returns the new backup. */
    @Nullable
    public static File create(File target, boolean directory) throws IOException {
        if (target == null || !target.exists()) return null;
        File backup = nextFree(target);
        if (directory) {
            DatabaseFiles.copyTree(target, backup);
        } else {
            SqliteSave.copyFile(target, backup);
        }
        // Use the copy time for pruning order, not the source mtime.
        //noinspection ResultOfMethodCallIgnored
        backup.setLastModified(System.currentTimeMillis());
        prune(target);
        return backup;
    }

    /** Creates a SQLite-aware restore point (main file plus live sidecars). */
    @Nullable
    public static File createSqlite(File target) throws IOException {
        if (target == null || !target.isFile()) return null;
        File backup = nextFree(target);
        SqliteSave.copyFile(target, backup);
        for (String suffix : new String[]{"-wal", "-journal", "-shm"}) {
            File sidecar = new File(target.getPath() + suffix);
            if (sidecar.isFile()) {
                SqliteSave.copyFile(sidecar, new File(backup.getPath() + suffix));
            }
        }
        checkpoint(backup);
        //noinspection ResultOfMethodCallIgnored
        backup.setLastModified(System.currentTimeMillis());
        prune(target);
        return backup;
    }

    /** Newest restore points first, including the legacy plain {@code .bak}. */
    public static List<File> list(File target) {
        List<File> found = new ArrayList<>();
        if (target == null) return found;
        File parent = target.getParentFile();
        if (parent == null) return found;
        String prefix = target.getName() + SUFFIX;
        File[] children = parent.listFiles();
        if (children == null) return found;
        for (File child : children) {
            if (!child.getName().startsWith(prefix)) continue;
            if (child.isFile() || child.isDirectory()) found.add(child);
        }
        found.sort(Comparator.comparingLong(File::lastModified).reversed());
        return found;
    }

    @Nullable
    public static File latest(File target) {
        List<File> all = list(target);
        return all.isEmpty() ? null : all.get(0);
    }

    /**
     * Copies a restore point back over its database. Existing sidecars are
     * removed when the backup has none, so an old WAL cannot leak into the
     * restored state.
     */
    public static void restore(File backup, File target, boolean directory) throws IOException {
        if (backup == null || !backup.exists()) throw new IOException("The backup is missing");
        if (directory) {
            File parent = target.getParentFile();
            if (parent == null) throw new IOException("The database folder is not available: " + target);
            DatabaseFiles.recoverInterrupted(target);
            File staging = new File(parent, "." + target.getName() + ".mprestore");
            File previous = new File(parent, "." + target.getName() + ".mpold");
            if (previous.exists() || DatabaseFiles.isSymbolicLink(previous)) {
                throw new IOException("An earlier restore was interrupted and the previous"
                        + " folder could not be restored yet: " + previous);
            }
            if (!backup.isDirectory()) {
                throw new IOException("The backup is not a folder: " + backup);
            }
            String expectedHash = DatabaseFiles.sha256Tree(backup);
            String originalHash = !target.exists() ? null
                    : target.isDirectory() ? DatabaseFiles.sha256Tree(target)
                    : DatabaseFiles.sha256(target);
            DatabaseFiles.deleteTree(staging);
            try {
                DatabaseFiles.copyTree(backup, staging);
            } catch (IOException e) {
                DatabaseFiles.deleteTree(staging);
                throw e;
            }
            try {
                // Same transactional swap as a directory save: the current
                // tree is retained at .mpold until the restored tree has
                // landed and verified, and kept there if even the rollback
                // fails.
                DatabaseFiles.swapStagedTree(staging, target, previous,
                        expectedHash, originalHash);
            } finally {
                DatabaseFiles.deleteTree(staging);
            }
            return;
        }

        for (String suffix : new String[]{"-wal", "-journal", "-shm"}) {
            SqliteSave.deleteQuiet(new File(target.getPath() + suffix));
        }
        SqliteSave.atomicCopy(backup, target);
        for (String suffix : new String[]{"-wal", "-journal", "-shm"}) {
            File sidecar = new File(backup.getPath() + suffix);
            if (sidecar.isFile()) {
                SqliteSave.copyFile(sidecar, new File(target.getPath() + suffix));
            }
        }
    }

    /** Returns the next unused backup path for {@code target}. */
    public static File nextBackupFile(File target) {
        return nextFree(target);
    }

    private static File nextFree(File target) {
        File parent = target.getParentFile();
        File base = new File(target.getPath() + SUFFIX);
        if (!base.exists()) return base;
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT)
                .format(new Date());
        File candidate = new File(parent, target.getName() + SUFFIX + "-" + stamp);
        int tie = 2;
        while (candidate.exists()) {
            candidate = new File(parent, target.getName() + SUFFIX + "-" + stamp + "-" + tie);
            tie++;
        }
        return candidate;
    }

    private static void prune(File target) {
        List<File> all = list(target);
        for (int i = KEEP; i < all.size(); i++) {
            File old = all.get(i);
            if (old.isDirectory()) DatabaseFiles.deleteTree(old);
            else SqliteSave.deleteQuiet(old);
        }
    }

    /**
     * Merges a copied WAL into a plain SQLite backup. Encrypted databases
     * refuse the open; the sidecars stay next to the backup in that case.
     */
    private static void checkpoint(File backup) {
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(backup.getPath(), null,
                    SQLiteDatabase.OPEN_READWRITE);
            db.execSQL("PRAGMA wal_checkpoint(TRUNCATE)");
        } catch (Exception ignored) {
            return;
        } finally {
            if (db != null) {
                try {
                    db.close();
                } catch (Exception ignored) {
                }
            }
        }
        for (String suffix : new String[]{"-wal", "-journal", "-shm"}) {
            File sidecar = new File(backup.getPath() + suffix);
            if (sidecar.isFile() && sidecar.length() == 0) SqliteSave.deleteQuiet(sidecar);
        }
    }
}
