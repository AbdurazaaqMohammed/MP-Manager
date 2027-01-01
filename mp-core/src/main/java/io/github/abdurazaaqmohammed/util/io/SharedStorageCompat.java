package io.github.abdurazaaqmohammed.util.io;

import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import java.io.File;
import java.io.FileDescriptor;
import java.io.IOException;
import java.util.Locale;


/** Keeps app-uid shared-storage I/O consistent with Android's FUSE view. */
final public class SharedStorageCompat {
    private SharedStorageCompat() {
    }

    private static String publicPath(File file) throws IOException {
        String path = file.getCanonicalPath();
        String relative;
        String primary = Environment.getExternalStorageDirectory().getCanonicalPath() + "/";
        if (path.startsWith(primary)) {
            relative = path.substring(primary.length());
        } else if (FileUtils.isOnSecondaryVolume(new File(path))) {
            int slash = path.indexOf('/', "/storage/".length());
            if (slash < 0) return null;
            relative = path.substring(slash + 1);
        } else {
            return null;
        }
        String lower = relative.toLowerCase(Locale.ROOT);
        if (lower.equals("android/data") || lower.startsWith("android/data/")
                || lower.equals("android/obb") || lower.startsWith("android/obb/")) return null;
        return path;
    }

    /** Public files should be unlinked through FUSE, even when root is enabled. */
    public static boolean canDeleteThroughApp(File file) {
        // Do not resolve canonical storage aliases or query StorageManager for
        // every /data or /system item in a 5000+ root selection. These paths
        // cannot be public FUSE paths in the first place.
        String path = file.getAbsolutePath();
        if (!(path.startsWith("/storage/") || path.equals("/sdcard") || path.startsWith("/sdcard/")
                || path.startsWith("/mnt/sdcard/") || path.startsWith("/mnt/media_rw/"))) return false;
        if (Build.VERSION.SDK_INT < 30 || !Environment.isExternalStorageManager()) return false;
        try {
            File parent = file.getParentFile();
            return publicPath(file) != null && file.exists() && file.canWrite()
                    && parent != null && parent.canWrite();
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * True when {@code file} lives inside a public folder on primary external
     * storage (excluding the storage root itself, {@code Android/data}, {@code Android/obb},
     * and secondary SD volumes), where a FUSE rename + Root {@code /data/media/0}
     * delete avoids per-file FUSE IPC latency without leaving orphan dentries.
     */
    public static boolean isPrimaryEmulatedPublicPath(File file) {
        if (!canDeleteThroughApp(file)) return false;
        try {
            String path = file.getCanonicalPath();
            String primary = Environment.getExternalStorageDirectory().getCanonicalPath() + "/";
            return path.startsWith(primary) && path.length() > primary.length();
        } catch (Exception ignored) {
            return false;
        }
    }

    static String escapeSqlLike(String value) {
        if (value == null || value.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' || c == '%' || c == '_') sb.append('\\');
            sb.append(c);
        }
        return sb.toString();
    }

    /**
     * Best-effort asynchronous MediaStore cleanup after Root deletes the contents
     * of a public directory through {@code /data/media/0} without triggering
     * blocking FUSE SQLite renames.
     */
    public static void purgeMediaStoreTreeAsync(Context context, String canonicalPath) {
        if (context == null || Build.VERSION.SDK_INT < 29 || canonicalPath == null || canonicalPath.isEmpty()) {
            return;
        }
        Context appContext = context.getApplicationContext();
        AppExecutors.io().execute(() -> {
            try {
                String primaryPrefix = Environment.getExternalStorageDirectory().getCanonicalPath() + "/";
                if (!canonicalPath.startsWith(primaryPrefix) || canonicalPath.length() <= primaryPrefix.length()) {
                    return;
                }
                ContentResolver cr = appContext.getContentResolver();
                Uri collection = MediaStore.Files.getContentUri("external");
                String escaped = escapeSqlLike(canonicalPath);
                cr.delete(collection,
                        MediaStore.MediaColumns.DATA + "=? OR "
                                + MediaStore.MediaColumns.DATA + " LIKE ? ESCAPE '\\'",
                        new String[]{canonicalPath, escaped + "/%"});
            } catch (Exception ignored) {
            }
        });
    }

    /**
     * A raw /data/media unlink can leave a positive FUSE dentry behind. Opening
     * the indexed destination through MediaStore recreates the lower file and
     * invalidates that dentry. "rw" deliberately does NOT truncate or delete
     * anything: an existing file, including one created concurrently, is safe.
     * Normal missing-parent and permission errors are left to the caller.
     */
    static boolean recoverDestination(File file) {
        if (Build.VERSION.SDK_INT < 30 || !Environment.isExternalStorageManager()) return false;
        Context context = io.github.abdurazaaqmohammed.util.misc.AppContextHolder.get();
        if (context == null) return false;
        try {
            String path = publicPath(file);
            File parent = file.getParentFile();
            if (path == null || parent == null || !parent.isDirectory() || file.isDirectory()) return false;

            // exists()/lstat() can both return cached attributes. A real open
            // must report ENOENT before we attempt to repair the destination.
            try {
                FileDescriptor descriptor = Os.open(file.getAbsolutePath(),
                        OsConstants.O_RDONLY | OsConstants.O_CLOEXEC | OsConstants.O_NOFOLLOW, 0);
                Os.close(descriptor);
                return false;
            } catch (ErrnoException error) {
                if (error.errno != OsConstants.ENOENT) return false;
            }

            Uri collection = MediaStore.Files.getContentUri("external");
            Uri uri;
            try (Cursor cursor = context.getContentResolver().query(collection,
                    new String[]{MediaStore.MediaColumns._ID}, MediaStore.MediaColumns.DATA + "=?",
                    new String[]{path}, null)) {
                if (cursor == null || !cursor.moveToFirst()) return false;
                uri = ContentUris.withAppendedId(collection, cursor.getLong(0));
            }
            try (ParcelFileDescriptor descriptor = context.getContentResolver().openFileDescriptor(uri, "rw")) {
                return descriptor != null;
            }
        } catch (Exception ignored) {
            // Keep the original I/O error if the provider cannot repair it.
            return false;
        }
    }
}
