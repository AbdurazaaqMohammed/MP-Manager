package io.github.abdurazaaqmohammed.domain.image;

/**
 * Pure math rules for image editing. Extracted from ImageEditActivity.
 * No Android types here. A rect is four ints: left, top, right, bottom.
 */
public final class ImageMathRules {

    public static final ImageMathRules defaultInstance = new ImageMathRules();

    private ImageMathRules() {
    }

    /**
     * Aspect ratio from the initial size (source lines 496-497).
     * A zero or negative height gives 1f.
     */
    public float aspectRatio(int initialW, int initialH) {
        return initialH > 0 ? initialW / (float) initialH : 1f;
    }

    /**
     * Height from width for a fixed ratio (source lines 559-560, 576-577).
     * Invalid input gives 0.
     */
    public int heightFromWidth(int width, float ratio) {
        return width > 0 && ratio > 0 ? Math.round(width / ratio) : 0;
    }

    /**
     * Width from height for a fixed ratio (source lines 594-595).
     * Invalid input gives 0.
     */
    public int widthFromHeight(int height, float ratio) {
        return height > 0 && ratio > 0 ? Math.round(height * ratio) : 0;
    }

    /**
     * Round rect edges to whole pixels (source lines 482-485).
     * Invalid input falls back to the full image (source lines 489-492).
     */
    public int[] roundCropRect(float left, float top, float right, float bottom,
                               int imageW, int imageH) {
        if (left >= 0 && top >= 0 && right > left && bottom > top) {
            return new int[]{Math.round(left), Math.round(top),
                    Math.round(right), Math.round(bottom)};
        }
        return new int[]{0, 0, imageW, imageH};
    }

    /**
     * Clamp rect edges into the image bounds (source lines 664-667).
     * Minimum edge values are 0 for left/top and 1 for right/bottom.
     */
    public int[] clampCropRect(int left, int top, int right, int bottom,
                               int imageW, int imageH) {
        int clampedLeft = Math.max(0, Math.min(left, imageW));
        int clampedTop = Math.max(0, Math.min(top, imageH));
        int clampedRight = Math.max(1, Math.min(right, imageW));
        int clampedBottom = Math.max(1, Math.min(bottom, imageH));
        return new int[]{clampedLeft, clampedTop, clampedRight, clampedBottom};
    }

    /**
     * Fit scale for the view area (source lines 1115-1141).
     * Invalid input gives 1f.
     */
    public float fitScale(int viewW, int viewH, int imageW, int imageH) {
        if (viewW > 0 && viewH > 0 && imageW > 0 && imageH > 0) {
            return Math.min(viewW / (float) imageW, viewH / (float) imageH);
        }
        return 1f;
    }
}
