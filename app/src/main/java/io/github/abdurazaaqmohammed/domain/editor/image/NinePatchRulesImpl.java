package io.github.abdurazaaqmohammed.domain.editor.image;

import java.util.Arrays;

public final class NinePatchRulesImpl implements NinePatchRules {

    public NinePatchRulesImpl() {}

    private static final int BORDER_BLACK = 0xFF000000;

    @Override
        public boolean isBlackBorderPixel(int argb) {
            return argb == BORDER_BLACK;
        }

    @Override
        public int[] stretchDivs(int[] pixels, int width, int height, boolean horizontal) {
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

    @Override
        public int[] inferPadding(int[] pixels, int width, int height) {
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

    @Override
        public int[] contentBox(int[] padding, int width, int height) {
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

    @Override
        public boolean isPaddingValid(int left, int right, int top, int bottom, int width, int height) {
            return left >= 0 && right >= 0 && top >= 0 && bottom >= 0
                    && (long) left + right < width
                    && (long) top + bottom < height;
        }

    @Override
        public int[] dedupeSorted(int[] values) {
            if (values == null || values.length == 0) return new int[0];
            int[] out = new int[values.length];
            int count = 0;
            for (int value : values) {
                if (count == 0 || out[count - 1] != value) out[count++] = value;
            }
            return count == out.length ? out : Arrays.copyOf(out, count);
        }

    @Override
        public int[][] pairedDivs(int[] xDivs, int[] yDivs) {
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
