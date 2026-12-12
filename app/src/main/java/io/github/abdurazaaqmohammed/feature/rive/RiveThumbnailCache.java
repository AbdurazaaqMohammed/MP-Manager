package io.github.abdurazaaqmohammed.feature.rive;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Small disk cache for Rive preview frames.
 *
 * <p>Frames are written as PNGs under {@code cache/rive-thumbs} and keyed by
 * the source path, size and modification time so a replaced file never shows
 * the old artwork. The viewer stores a frame after a successful load and the
 * file list reuses it before asking the background renderer for a new one.</p>
 */
public final class RiveThumbnailCache {

    private static final String DIR_NAME = "rive-thumbs";
    /** Longest edge of a stored preview; row icons render around 120 px. */
    public static final int THUMB_PX = 144;

    private RiveThumbnailCache() {
    }

    public static File cacheFile(Context context, File source) {
        if (context == null || source == null) return null;
        File dir = new File(context.getApplicationContext().getCacheDir(), DIR_NAME);
        return new File(dir, cacheKey(source) + ".png");
    }

    /** Cache key for a source file; package-visible for tests. */
    public static String cacheKey(File source) {
        if (source == null) return "";
        String raw = source.getAbsolutePath() + ':' + source.length() + ':' + source.lastModified();
        return sha1(raw);
    }

    /** Decodes the cached preview, or null when there is none (or it is unreadable). */
    public static Bitmap load(Context context, File source, int maxPx) {
        File cached = cacheFile(context, source);
        if (cached == null || !cached.isFile() || cached.length() <= 0) return null;
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bitmap = BitmapFactory.decodeFile(cached.getAbsolutePath(), options);
            if (bitmap == null) return null;
            if (maxPx > 0 && Math.max(bitmap.getWidth(), bitmap.getHeight()) > maxPx) {
                Bitmap scaled = scaleToFit(bitmap, maxPx);
                if (scaled != bitmap) bitmap.recycle();
                bitmap = scaled;
            }
            return bitmap;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Scales, compresses and replaces the cache entry on an IO thread. */
    public static void storeAsync(Context context, File source, Bitmap bitmap) {
        if (context == null || source == null || bitmap == null || bitmap.isRecycled()) return;
        final Context app = context.getApplicationContext();
        AppExecutors.io().execute(() -> {
            File target = cacheFile(app, source);
            if (target == null) return;
            File dir = target.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return;
            Bitmap scaled = bitmap;
            try {
                if (Math.max(bitmap.getWidth(), bitmap.getHeight()) > THUMB_PX) {
                    scaled = scaleToFit(bitmap, THUMB_PX);
                }
                File temp = new File(target.getPath() + ".tmp");
                try (FileOutputStream out = new FileOutputStream(temp)) {
                    if (!scaled.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        //noinspection ResultOfMethodCallIgnored
                        temp.delete();
                        return;
                    }
                }
                if (!temp.renameTo(target)) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                    //noinspection ResultOfMethodCallIgnored
                    temp.renameTo(target);
                }
            } catch (IOException ignored) {
            } finally {
                if (scaled != bitmap) scaled.recycle();
            }
        });
    }

    private static Bitmap scaleToFit(Bitmap bitmap, int maxPx) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        if (width <= 0 || height <= 0) return bitmap;
        float ratio = (float) maxPx / Math.max(width, height);
        int targetW = Math.max(1, Math.round(width * ratio));
        int targetH = Math.max(1, Math.round(height * ratio));
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true);
    }

    private static String sha1(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] hash = digest.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) hex.append(String.format("%02x", b & 0xff));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(value.hashCode());
        }
    }
}
