package io.github.abdurazaaqmohammed.util.misc;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import io.github.abdurazaaqmohammed.util.image.ImageContainerNormalizer;

/**
 * Bounded Bitmap decoding helpers to prevent OutOfMemoryError and Binder
 * TransactionTooLargeException when handling high-resolution images or album art.
 * Malformed WebP data gets one normalized decode retry.
 */
public final class BitmapUtils {

    private BitmapUtils() {
    }

    public static Bitmap decodeSampled(byte[] data, int maxDimPx) {
        if (data == null || data.length == 0 || maxDimPx <= 0) return null;
        return decodeWithRepair(data, maxDimPx);
    }

    /** Decodes bytes directly when {@code maxDimPx <= 0}, otherwise scales down. */
    public static Bitmap decodeWithRepair(byte[] data, int maxDimPx) {
        if (data == null || data.length == 0) return null;
        Bitmap decoded = decodeRaw(data, maxDimPx);
        if (decoded != null) return decoded;
        byte[] normalized = ImageContainerNormalizer.normalize(data);
        if (normalized != data) {
            decoded = decodeRaw(normalized, maxDimPx);
            if (decoded != null) return decoded;
        }
        byte[] stripped = ImageContainerNormalizer.stripMetadata(normalized);
        return stripped != normalized ? decodeRaw(stripped, maxDimPx) : null;
    }

    private static Bitmap decodeRaw(byte[] data, int maxDimPx) {
        if (maxDimPx > 0) return decodeSampledRaw(data, maxDimPx);
        try {
            return BitmapFactory.decodeByteArray(data, 0, data.length);
        } catch (OutOfMemoryError | Exception ignored) {
            return null;
        }
    }

    private static Bitmap decodeSampledRaw(byte[] data, int maxDimPx) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null;

            opts.inSampleSize = calculateInSampleSize(opts.outWidth, opts.outHeight, maxDimPx, maxDimPx);
            opts.inJustDecodeBounds = false;
            Bitmap decoded = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            if (decoded == null) return null;

            int w = decoded.getWidth();
            int h = decoded.getHeight();
            if (w <= maxDimPx && h <= maxDimPx) return decoded;

            float scale = Math.min(maxDimPx / (float) w, maxDimPx / (float) h);
            int targetW = Math.max(1, Math.round(w * scale));
            int targetH = Math.max(1, Math.round(h * scale));
            Bitmap scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true);
            if (scaled != decoded) decoded.recycle();
            return scaled;
        } catch (OutOfMemoryError | Exception ignored) {
            return null;
        }
    }

    public static int calculateInSampleSize(int width, int height, int reqWidth, int reqHeight) {
        int inSampleSize = 1;
        if (height > reqHeight || width > reqWidth) {
            int halfHeight = height / 2;
            int halfWidth = width / 2;
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }
        return inSampleSize;
    }
}
