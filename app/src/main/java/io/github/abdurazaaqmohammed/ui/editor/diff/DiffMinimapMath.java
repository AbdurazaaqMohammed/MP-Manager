package io.github.abdurazaaqmohammed.ui.editor.diff;

import java.util.Arrays;
import java.util.List;

/**
 * Pure bucket quantization and slider thumb math for {@link DiffMinimapScrollerView}.
 */
public final class DiffMinimapMath {

    public enum MarkerKind {
        NONE,
        INSERT,
        DELETE,
        CHANGE
    }

    public static final int MINIMAP_BUCKETS = 256;

    private DiffMinimapMath() {
    }

    /** Populates fixed-resolution color buckets from {@code kinds} for O(1) minimap rendering. */
    public static void populateBuckets(List<MarkerKind> kinds,
                                       int[] bucketsOut,
                                       int insertColor,
                                       int deleteColor,
                                       int changeColor) {
        Arrays.fill(bucketsOut, 0);
        if (kinds == null || kinds.isEmpty() || bucketsOut.length == 0) return;
        int total = kinds.size();
        int bucketCount = bucketsOut.length;
        for (int i = 0; i < total; i++) {
            MarkerKind kind = kinds.get(i);
            if (kind == null || kind == MarkerKind.NONE) continue;
            int color = switch (kind) {
                case INSERT -> insertColor;
                case DELETE -> deleteColor;
                default -> changeColor;
            };
            int bucket = Math.max(0, Math.min(bucketCount - 1, (int) ((long) i * bucketCount / total)));
            if (bucketsOut[bucket] == 0 || kind != MarkerKind.CHANGE) {
                bucketsOut[bucket] = color;
            }
        }
    }

    public static float clampFraction(float fraction) {
        return Math.max(0f, Math.min(1f, fraction));
    }

    public static int targetAdapterPosition(float fraction, int itemCount) {
        if (itemCount <= 1) return 0;
        return Math.max(0, Math.min(itemCount - 1, Math.round(clampFraction(fraction) * (itemCount - 1))));
    }

    public static float computeThumbHeight(float trackHeight, int scrollExtent, int scrollRange, float minThumbHeight) {
        if (trackHeight <= 0f) return 0f;
        float clampedMin = Math.min(trackHeight, Math.max(1f, minThumbHeight));
        if (scrollRange <= 0 || scrollExtent <= 0) return clampedMin;
        float proportional = trackHeight * ((float) scrollExtent / scrollRange);
        return Math.max(clampedMin, Math.min(trackHeight, proportional));
    }
}
