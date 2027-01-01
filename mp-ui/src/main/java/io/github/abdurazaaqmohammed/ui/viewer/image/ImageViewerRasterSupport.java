package io.github.abdurazaaqmohammed.ui.viewer.image;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;

import androidx.exifinterface.media.ExifInterface;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.viewer.image.ImageSourceInfo;
import io.github.abdurazaaqmohammed.util.image.ImageContainerNormalizer;
import io.github.abdurazaaqmohammed.util.image.LivePhotoDetector;
import io.github.abdurazaaqmohammed.util.misc.BitmapUtils;

/**
 * Raster image loading support. It handles LIVP containers and malformed WebP
 * containers before it delegates to the platform bitmap decoder.
 */
final class ImageViewerRasterSupport {

    private static final long MAX_REPAIR_BYTES = 128L * 1024 * 1024;
    private static final String[] EXIF_TAGS = {
            ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
            ExifInterface.TAG_DATETIME, ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_ISO_SPEED_RATINGS,
            ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FLASH,
            ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_APERTURE_VALUE,
            ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_IMAGE_WIDTH, ExifInterface.TAG_IMAGE_LENGTH,
            ExifInterface.TAG_ORIENTATION, ExifInterface.TAG_SOFTWARE,
            ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT,
            ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_EXIF_VERSION, ExifInterface.TAG_FLASH_ENERGY,
            ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_USER_COMMENT
    };

    private final File livpCacheDir;

    ImageViewerRasterSupport(Context context) {
        File cache = context == null ? null : context.getCacheDir();
        this.livpCacheDir = cache == null ? null : new File(cache, "livp_cache");
    }

    int[] readDimensions(String path) {
        if (path == null) return null;
        String resolved = resolvePath(path);
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        decodeWithFallback(resolved, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int w = bounds.outWidth;
        int h = bounds.outHeight;
        try {
            if (swapsAxes(exifOrientation(resolved))) {
                int swap = w;
                w = h;
                h = swap;
            }
        } catch (Exception ignored) {
        }
        return new int[]{w, h};
    }

    ImageSourceInfo readInfo(File original) {
        if (original == null) return null;
        String resolved = resolvePath(original.getAbsolutePath());
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        decodeWithFallback(resolved, bounds);
        int w = Math.max(0, bounds.outWidth);
        int h = Math.max(0, bounds.outHeight);
        int orientation = ExifInterface.ORIENTATION_NORMAL;
        boolean exifAvailable = false;
        Map<String, String> tags = new LinkedHashMap<>();
        float[] gps = null;
        if (resolved.equals(original.getAbsolutePath())) {
            try {
                ExifInterface exif = new ExifInterface(resolved);
                exifAvailable = true;
                orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL);
                for (String tag : EXIF_TAGS) {
                    String value = exif.getAttribute(tag);
                    if (value != null && !value.isEmpty()) tags.put(tag, value);
                }
                float[] latLong = new float[2];
                if (exif.getLatLong(latLong)) gps = latLong;
            } catch (Exception ignored) {
            }
        }
        int orientedW = w;
        int orientedH = h;
        if (swapsAxes(orientation)) {
            orientedW = h;
            orientedH = w;
        }
        return new ImageSourceInfo(original.getAbsolutePath(), bounds.outMimeType,
                extensionOf(original.getName()), w, h, orientedW, orientedH,
                orientation, false, exifAvailable, tags, gps);
    }

    Bitmap decodeFile(File file) {
        if (file == null) return null;
        String resolved = resolvePath(file.getAbsolutePath());
        return decodeWithFallback(resolved, null);
    }

    Bitmap decodeStream(InputStream input) {
        if (input == null) return null;
        try {
            BufferStream out = new BufferStream();
            byte[] buf = new byte[65536];
            while (true) {
                int n = input.read(buf);
                if (n < 0) break;
                if (n == 0) {
                    int single = input.read();
                    if (single < 0) break;
                    buf[0] = (byte) single;
                    n = 1;
                }
                if (out.size() + (long) n > MAX_REPAIR_BYTES) {
                    // Too large to repair in memory: decode the buffered prefix,
                    // this chunk and the remaining stream without an extra copy.
                    InputStream prefix = out.openBuffer();
                    InputStream current = new ByteArrayInputStream(buf, 0, n);
                    InputStream combined = new SequenceInputStream(
                            new SequenceInputStream(prefix, current), input);
                    return BitmapFactory.decodeStream(combined);
                }
                out.write(buf, 0, n);
            }
            return decodeBytes(out.toByteArray(), 0);
        } catch (Exception e) {
            return null;
        }
    }

    /** Exposes the internal buffer so oversized streams avoid a second copy. */
    private static final class BufferStream extends ByteArrayOutputStream {
        InputStream openBuffer() {
            return new ByteArrayInputStream(buf, 0, count);
        }
    }

    Bitmap decodeBytes(byte[] data, int maxSizePx) {
        return BitmapUtils.decodeWithRepair(data, maxSizePx);
    }

    Bitmap decodeSampled(String path, int maxSize) {
        if (path == null || maxSize <= 0) return null;
        String resolved = resolvePath(path);
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        decodeWithFallback(resolved, bounds);
        int sample = 1;
        int largest = Math.max(bounds.outWidth, bounds.outHeight);
        while (largest / (sample * 2) >= maxSize && sample < 16) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        opts.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap bitmap = null;
        try {
            bitmap = decodeWithFallback(resolved, opts);
        } catch (OutOfMemoryError e) {
            opts.inSampleSize = sample * 2;
            try {
                bitmap = decodeWithFallback(resolved, opts);
            } catch (OutOfMemoryError ignored) {
                return null;
            }
        }
        if (bitmap == null) {
            // A second attempt handles files where the first byte stream was truncated.
            byte[] bytes = readFileBytes(resolved);
            if (bytes != null) bitmap = decodeBytes(bytes, maxSize);
        }
        if (bitmap == null) return null;
        try {
            Matrix matrix = orientationMatrix(exifOrientation(resolved));
            if (matrix != null) {
                Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0,
                        bitmap.getWidth(), bitmap.getHeight(), matrix, true);
                if (rotated != bitmap) bitmap.recycle();
                bitmap = rotated;
            }
        } catch (Exception ignored) {
        }
        return bitmap;
    }

    Bitmap decodeSampled(File file, int maxSize) {
        return file == null ? null : decodeSampled(file.getAbsolutePath(), maxSize);
    }

    private Bitmap decodeWithFallback(String path, BitmapFactory.Options opts) {
        Bitmap bitmap = null;
        try {
            bitmap = BitmapFactory.decodeFile(path, opts);
        } catch (OutOfMemoryError e) {
            throw e;
        } catch (Exception ignored) {
        }
        if (bitmap != null || boundsDecoded(opts)) return bitmap;
        if (!isWebpLike(path)) return bitmap;
        byte[] data = readFileBytes(path);
        if (data == null) return null;
        BitmapFactory.Options retry = cloneOptions(opts);
        bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, retry);
        if (bitmap != null || boundsDecoded(retry)) {
            copyBounds(retry, opts);
            return bitmap;
        }
        byte[] normalized = ImageContainerNormalizer.normalize(data);
        if (normalized != data) {
            retry = cloneOptions(opts);
            bitmap = BitmapFactory.decodeByteArray(normalized, 0, normalized.length, retry);
            if (bitmap != null || boundsDecoded(retry)) {
                copyBounds(retry, opts);
                return bitmap;
            }
        }
        byte[] stripped = ImageContainerNormalizer.stripMetadata(normalized);
        if (stripped == normalized) return null;
        retry = cloneOptions(opts);
        bitmap = BitmapFactory.decodeByteArray(stripped, 0, stripped.length, retry);
        if (bitmap != null || boundsDecoded(retry)) copyBounds(retry, opts);
        return bitmap;
    }

    private String resolvePath(String path) {
        if (path == null) return null;
        if (!path.toLowerCase(Locale.ROOT).endsWith(".livp")) return path;
        if (livpCacheDir == null) return path;
        try {
            File still = LivePhotoDetector.extractStillImage(new File(path), livpCacheDir);
            return still.getAbsolutePath();
        } catch (Exception ignored) {
            return path;
        }
    }

    private static byte[] readFileBytes(String path) {
        File file = new File(path);
        if (!file.isFile() || file.length() <= 0 || file.length() > MAX_REPAIR_BYTES) {
            return null;
        }
        byte[] data = new byte[(int) file.length()];
        try (FileInputStream in = new FileInputStream(file)) {
            int offset = 0;
            while (offset < data.length) {
                int n = in.read(data, offset, data.length - offset);
                if (n <= 0) break;
                offset += n;
            }
            if (offset == data.length) return data;
        } catch (IOException ignored) {
        }
        return null;
    }

    private static boolean isWebpLike(String path) {
        try (FileInputStream in = new FileInputStream(path)) {
            byte[] head = new byte[12];
            int n = 0;
            while (n < head.length) {
                int read = in.read(head, n, head.length - n);
                if (read <= 0) break;
                n += read;
            }
            if (n >= 5 && (head[0] & 0xFF) == 0x2F) return true;
            if (n >= 10 && (head[0] & 0x01) == 0
                    && (head[3] & 0xFF) == 0x9D
                    && (head[4] & 0xFF) == 0x01
                    && (head[5] & 0xFF) == 0x2A) return true;
            return n >= 12 && head[8] == 'W' && head[9] == 'E'
                    && head[10] == 'B' && head[11] == 'P';
        } catch (IOException ignored) {
            return false;
        }
    }

    private static BitmapFactory.Options cloneOptions(BitmapFactory.Options source) {
        if (source == null) return null;
        BitmapFactory.Options copy = new BitmapFactory.Options();
        copy.inJustDecodeBounds = source.inJustDecodeBounds;
        copy.inSampleSize = source.inSampleSize;
        copy.inPreferredConfig = source.inPreferredConfig;
        return copy;
    }

    private static boolean boundsDecoded(BitmapFactory.Options opts) {
        return opts != null && opts.inJustDecodeBounds
                && opts.outWidth > 0 && opts.outHeight > 0;
    }

    private static void copyBounds(BitmapFactory.Options from, BitmapFactory.Options to) {
        if (from == null || to == null) return;
        to.outWidth = from.outWidth;
        to.outHeight = from.outHeight;
        to.outMimeType = from.outMimeType;
    }

    private static int exifOrientation(String path) throws IOException {
        return new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL);
    }

    private static boolean swapsAxes(int orientation) {
        return orientation == ExifInterface.ORIENTATION_ROTATE_90
                || orientation == ExifInterface.ORIENTATION_ROTATE_270
                || orientation == ExifInterface.ORIENTATION_TRANSPOSE
                || orientation == ExifInterface.ORIENTATION_TRANSVERSE;
    }

    private static Matrix orientationMatrix(int orientation) {
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.postScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.postRotate(90);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.postRotate(270);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270);
                break;
            default:
                return null;
        }
        return matrix;
    }

    private static String extensionOf(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot >= 0 && dot + 1 < name.length()
                ? name.substring(dot + 1).toLowerCase(Locale.ROOT)
                : "";
    }
}
