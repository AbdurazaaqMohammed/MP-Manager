package io.github.abdurazaaqmohammed.util.media;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.os.Build;

/**
 * Extracts bounded video thumbnails without decoding full-resolution frames.
 *
 * <p>MediaMetadataRetriever#getFrameAtTime decodes a full video frame before
 * the caller can scale it. A 4K frame costs about 33 MB. API 27 adds
 * getScaledFrameAtTime, which decodes directly at the requested size. The
 * legacy path still scales the result down and recycles the source frame.
 */
public final class VideoThumbnailExtractor {

    public static final int DEFAULT_MAX_PX = 256;

    private VideoThumbnailExtractor() {
    }

    /** Returns a bounded bitmap frame, or null when the file has no frame. */
    public static Bitmap loadThumbnail(String path, int maxPx) {
        if (path == null || path.isEmpty()) return null;
        int limit = maxPx > 0 ? Math.min(maxPx, 1024) : DEFAULT_MAX_PX;
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(path);
            Bitmap frame = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                int[] target = scaledTarget(retriever, limit);
                if (target != null) {
                    try {
                        frame = retriever.getScaledFrameAtTime(
                                -1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                target[0], target[1]);
                    } catch (RuntimeException | LinkageError ignored) {
                        frame = null;
                    }
                }
            }
            if (frame == null) {
                try {
                    frame = retriever.getFrameAtTime(
                            -1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                } catch (OutOfMemoryError | RuntimeException ignored) {
                    frame = null;
                }
            }
            return bound(frame, limit);
        } catch (OutOfMemoryError | RuntimeException ignored) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
    }

    private static int[] scaledTarget(MediaMetadataRetriever retriever, int limit) {
        int width = parsePositive(retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
        int height = parsePositive(retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
        if (width <= 0 || height <= 0) return null;
        int rotation = parsePositive(retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
        if (rotation == 90 || rotation == 270) {
            int swap = width;
            width = height;
            height = swap;
        }
        if (width <= limit && height <= limit) return new int[]{width, height};
        if (width >= height) {
            return new int[]{limit, Math.max(1, (int) Math.round(height * (limit / (double) width)))};
        }
        return new int[]{Math.max(1, (int) Math.round(width * (limit / (double) height))), limit};
    }

    private static int parsePositive(String value) {
        if (value == null) return -1;
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed > 0 ? parsed : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static Bitmap bound(Bitmap source, int limit) {
        if (source == null) return null;
        int width = source.getWidth();
        int height = source.getHeight();
        if (width <= 0 || height <= 0) {
            source.recycle();
            return null;
        }
        if (width <= limit && height <= limit) return source;
        float scale = Math.min(limit / (float) width, limit / (float) height);
        int targetW = Math.max(1, Math.round(width * scale));
        int targetH = Math.max(1, Math.round(height * scale));
        try {
            Bitmap scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true);
            if (scaled != source) source.recycle();
            return scaled;
        } catch (OutOfMemoryError | RuntimeException ignored) {
            source.recycle();
            return null;
        }
    }
}
