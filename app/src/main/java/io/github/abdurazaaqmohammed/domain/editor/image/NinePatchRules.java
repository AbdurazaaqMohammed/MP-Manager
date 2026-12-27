package io.github.abdurazaaqmohammed.domain.editor.image;

import java.util.Arrays;

/**
 * Pure pixel and coordinate rules for nine-patch editing.
 *
 * <p>Border scans take a row-major ARGB pixel buffer that still carries its
 * 1px guide border. Div pairs and padding values use interior coordinates
 * (origin {@code 0} at the first interior pixel, exclusive end), matching the
 * {@code npTc} layout produced by {@code aapt}. Corners and the outer ring
 * itself never count as interior pixels. No Android or UI types are used.</p>
 */
public final class NinePatchRules {

    /** Opaque black guide-line marker required on nine-patch borders. */
    private static final int BORDER_BLACK = 0xFF000000;

    private NinePatchRules() {
    }

    /** True when an ARGB pixel is an opaque black guide-line pixel. */
    public static boolean isBlackBorderPixel(int argb) {
        return argb == BORDER_BLACK;
    }

    /**
     * Reads stretch divs from the 1px border as {@code [start0, end0, ...]}
     * pairs in interior coordinates ({@code [start, end)} spans).
     *
     * <p>Scans the top row interior when {@code horizontal} is true, otherwise
     * the left column interior. Corners are skipped. Returns an empty array
     * when no black run exists or the buffer/dimensions are invalid (a bordered
     * grid needs at least {@code width >= 3} and {@code height >= 3}).</p>
     */
    public static int[] stretchDivs(int[] pixels, int width, int height, boolean horizontal) {
        if (!isValidGrid(pixels, width, height)) return new int[0];
        int limit = horizontal ? width : height;
        int[] out = new int[limit];
        int count = 0;
        int i = 1;
        while (i < limit - 1) {
            if (!isBlackBorderPixel(borderPixel(pixels, width, i, horizontal))) {
                i++;
                continue;
            }
            int start = i;
            while (i < limit - 1 && isBlackBorderPixel(borderPixel(pixels, width, i, horizontal))) {
                i++;
            }
            out[count++] = start - 1;
            out[count++] = i - 1;
        }
        return count == out.length ? out : Arrays.copyOf(out, count);
    }

    /**
     * Infers content padding as {@code [left, right, top, bottom]} in interior
     * margins from the bottom and right border black spans.
     *
     * <p>When the bottom border has no black span, horizontal margins fall back
     * to the first top-border stretch pair (and to zero margins when that is
     * empty too); likewise vertical margins fall back to the first left-border
     * stretch pair. Invalid grids return all-zero padding.</p>
     */
    public static int[] inferPadding(int[] pixels, int width, int height) {
        if (!isValidGrid(pixels, width, height)) return new int[4];
        int innerWidth = width - 2;
        int innerHeight = height - 2;

        int firstX = -1;
        int lastX = -1;
        int bottomOffset = (height - 1) * width;
        for (int x = 1; x < width - 1; x++) {
            if (isBlackBorderPixel(pixels[bottomOffset + x])) {
                if (firstX < 0) firstX = x;
                lastX = x;
            }
        }
        int left;
        int right;
        if (firstX >= 0) {
            left = firstX - 1;
            right = Math.max(0, innerWidth - lastX);
        } else {
            int[] xDivs = stretchDivs(pixels, width, height, true);
            left = xDivs.length >= 2 ? xDivs[0] : 0;
            right = xDivs.length >= 2 ? Math.max(0, innerWidth - xDivs[1]) : 0;
        }

        int firstY = -1;
        int lastY = -1;
        int rightOffset = width - 1;
        for (int y = 1; y < height - 1; y++) {
            if (isBlackBorderPixel(pixels[y * width + rightOffset])) {
                if (firstY < 0) firstY = y;
                lastY = y;
            }
        }
        int top;
        int bottom;
        if (firstY >= 0) {
            top = firstY - 1;
            bottom = Math.max(0, innerHeight - lastY);
        } else {
            int[] yDivs = stretchDivs(pixels, width, height, false);
            top = yDivs.length >= 2 ? yDivs[0] : 0;
            bottom = yDivs.length >= 2 ? Math.max(0, innerHeight - yDivs[1]) : 0;
        }
        return new int[]{left, right, top, bottom};
    }

    /**
     * Content rectangle for {@code padding} in {@code [left, right, top, bottom]}
     * order against an interior bitmap of {@code width x height}. Returns
     * {@code [left, top, rightEdge, bottomEdge]} ready to draw, or {@code null}
     * when negative or when the box leaves no drawable content area.
     */
    public static int[] contentBox(int[] padding, int width, int height) {
        if (padding == null || padding.length < 4 || width <= 0 || height <= 0) return null;
        int left = padding[0];
        int top = padding[2];
        long rightEdge = (long) width - padding[1];
        long bottomEdge = (long) height - padding[3];
        if (left < 0 || top < 0 || rightEdge <= left || bottomEdge <= top
                || rightEdge > Integer.MAX_VALUE || bottomEdge > Integer.MAX_VALUE) {
            return null;
        }
        return new int[]{left, top, (int) rightEdge, (int) bottomEdge};
    }

    /**
     * True when padding values {@code (left, right, top, bottom)} are
     * non-negative and leave at least one pixel of content on both axes of a
     * {@code width x height} interior bitmap. Uses long sums to avoid overflow.
     */
    public static boolean isPaddingValid(int left, int right, int top, int bottom,
                                         int width, int height) {
        return left >= 0 && right >= 0 && top >= 0 && bottom >= 0
                && (long) left + right < width
                && (long) top + bottom < height;
    }

    /** Collapses consecutive duplicates in an already sorted div array. */
    public static int[] dedupeSorted(int[] values) {
        if (values == null || values.length == 0) return new int[0];
        int[] out = new int[values.length];
        int count = 0;
        for (int value : values) {
            if (count == 0 || out[count - 1] != value) out[count++] = value;
        }
        return count == out.length ? out : Arrays.copyOf(out, count);
    }

    /**
     * Sorted, deduplicated {@code {xDivs, yDivs}} for saving, or {@code null}
     * when either axis has an odd div count after collapsing duplicates.
     */
    public static int[][] pairedDivs(int[] xDivs, int[] yDivs) {
        int[] x = sortedCopy(xDivs);
        int[] y = sortedCopy(yDivs);
        x = dedupeSorted(x);
        y = dedupeSorted(y);
        if ((x.length & 1) != 0 || (y.length & 1) != 0) return null;
        return new int[][]{x, y};
    }

    private static boolean isValidGrid(int[] pixels, int width, int height) {
        return pixels != null && width >= 3 && height >= 3
                && (long) width * height <= pixels.length;
    }

    private static int borderPixel(int[] pixels, int width, int index, boolean horizontal) {
        return horizontal ? pixels[index] : pixels[index * width];
    }

    private static int[] sortedCopy(int[] values) {
        if (values == null || values.length == 0) return new int[0];
        int[] copy = values.clone();
        Arrays.sort(copy);
        return copy;
    }
}
