package io.github.abdurazaaqmohammed.util.misc;

import android.content.Context;

import java.io.File;

/**
 * Single app-private, non-backed-up root for all downloaded optional add-ons
 * ({@code no_backup/addons/}), with one-time zero-copy migration from legacy paths.
 */
public final class AddonsDir {

    public static final String ROOT_NAME = "addons";

    private AddonsDir() {
    }

    /** Returns {@code no_backup/addons} without creating it on disk. */
    public static File root(Context context) {
        return new File(context.getNoBackupFilesDir(), ROOT_NAME);
    }

    /** Returns {@code no_backup/addons/<name>} without creating it on disk. */
    public static File dir(Context context, String name) {
        return new File(root(context), name);
    }

    /**
     * Migrates {@code legacy} to {@code no_backup/addons/<name>} via {@link File#renameTo(File)}
     * when the legacy location exists and the new one does not. Falls back to {@code legacy} if
     * the move fails so existing installs remain usable.
     */
    public static File migrateDir(Context context, String name, File legacy) {
        return migrate(legacy, dir(context, name));
    }

    /** Same-filesystem zero-copy migration for a single file or directory. */
    public static synchronized File migrate(File legacy, File target) {
        if (legacy != null && legacy.exists() && !target.exists()) {
            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            if (!legacy.renameTo(target)) {
                return legacy;
            }
        }
        return target;
    }

    /** Ensures {@code dir} exists and returns it. */
    public static File ensureDir(File dir) {
        if (dir != null && !dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    /** Retain the catalog and migrate both legacy locations before use. */
    public static File catalogFile(Context context) {
        return migrateCatalog(context.getFilesDir(), context.getCacheDir(), dir(context, "packs-catalog.json"));
    }

    static File migrateCatalog(File files, File cache, File target) {
        ensureDir(target.getParentFile());
        File cached = migrate(new File(cache, "packs-catalog.json"), target);
        File legacy = migrate(new File(files, "packs-catalog.json"), target);
        return cached.exists() ? cached : legacy;
    }

    /**
     * Move legacy add-on folders and catalogs into {@code no_backup/addons/}.
     * Move legacy temporary downloads into internal {@code cache/}.
     * Safe to call repeatedly: each move is a zero-copy same-filesystem {@link File#renameTo(File)}
     * guarded by {@link #migrate(File, File)}.
     */
    public static void migrateAllLegacy(Context context) {
        if (context == null) return;
        File files = context.getFilesDir();
        File noBackup = context.getNoBackupFilesDir();
        File cache = context.getCacheDir();
        File cortex = dir(context, "cortex");

        migrateDir(context, "tools", new File(files, "packs"));
        migrateDir(context, "languages", new File(files, "language-packs"));
        migrateDir(context, "reader-packs", new File(files, "reader-packs"));
        migrate(new File(files, "rootfs"), new File(cortex, "rootfs"));
        migrate(new File(files, "cortex-apt.stamp"), new File(cortex, "cortex-apt.stamp"));
        migrateDir(context, "aapt2", new File(noBackup, "aapt2"));
        migrateDir(context, "codecs", new File(noBackup, "codecs"));
        migrateDir(context, "native-re", new File(noBackup, "native-re"));

        migrate(new File(files, "cortex-download"), new File(cache, "cortex-download"));
        catalogFile(context);
    }
}
