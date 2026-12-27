package io.github.abdurazaaqmohammed.domain.editor.image;

import java.util.Arrays;

public interface NinePatchRules {
    boolean isBlackBorderPixel(int argb);
    int[] stretchDivs(int[] pixels, int width, int height, boolean horizontal);
    int[] inferPadding(int[] pixels, int width, int height);
    int[] contentBox(int[] padding, int width, int height);
    boolean isPaddingValid(int left, int right, int top, int bottom, int width, int height);
    int[] dedupeSorted(int[] values);
    int[][] pairedDivs(int[] xDivs, int[] yDivs);
}
