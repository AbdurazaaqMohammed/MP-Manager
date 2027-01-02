package io.github.abdurazaaqmohammed.domain.editor.image;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import io.github.abdu.domain.editor.image.NinePatchRules;
import io.github.abdu.domain.editor.image.NinePatchRulesImpl;

/**
 * Pure JVM tests for nine-patch border, div-pair and padding rules using
 * synthetic ARGB matrices (3x3, 5x5 and edge-case grids). No Android runtime.
 */
public class NinePatchRulesTest {
    private static final io.github.abdu.domain.editor.image.NinePatchRules svc_ninePatchRules = new io.github.abdu.domain.editor.image.NinePatchRulesImpl();


    private static final int BLACK = 0xFF000000;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int TRANSPARENT = 0x00000000;

    @Test
    public void blackBorderPixelMatchesOnlyOpaqueBlack() {
        assertTrue(svc_ninePatchRules.isBlackBorderPixel(BLACK));
        assertFalse(svc_ninePatchRules.isBlackBorderPixel(TRANSPARENT));
        assertFalse(svc_ninePatchRules.isBlackBorderPixel(WHITE));
        assertFalse(svc_ninePatchRules.isBlackBorderPixel(0xFFFF0000));
        assertFalse(svc_ninePatchRules.isBlackBorderPixel(0x80000000));
        assertFalse(svc_ninePatchRules.isBlackBorderPixel(0xFF010101));
    }

    @Test
    public void threeByThreeBorderDivsStartAndEnd() {
        int[] p = grid(3, 3, TRANSPARENT);
        p[1] = BLACK; // top border interior x=1
        p[3] = BLACK; // left border interior y=1

        assertArrayEquals(new int[]{0, 1}, svc_ninePatchRules.stretchDivs(p, 3, 3, true));
        assertArrayEquals(new int[]{0, 1}, svc_ninePatchRules.stretchDivs(p, 3, 3, false));
    }

    @Test
    public void fiveByFiveMultipleStretchRunsArePairedInOrder() {
        int[] p = grid(5, 5, WHITE);
        p[1] = BLACK; // top x=1 -> interior [0, 1)
        p[3] = BLACK; // top x=3 -> interior [2, 3)
        p[2 * 5] = BLACK; // left y=2 -> interior [1, 2)

        assertArrayEquals(new int[]{0, 1, 2, 3}, svc_ninePatchRules.stretchDivs(p, 5, 5, true));
        assertArrayEquals(new int[]{1, 2}, svc_ninePatchRules.stretchDivs(p, 5, 5, false));
    }

    @Test
    public void noBlackFullBlackAndCornersBehave() {
        int[] p = grid(5, 5, WHITE);
        p[0] = BLACK;          // top-left corner ignored
        p[4] = BLACK;          // top-right corner ignored
        p[20] = BLACK;         // bottom-left corner ignored
        p[24] = BLACK;         // bottom-right corner ignored
        p[1] = 0xFFFF0000;     // red is not a black border pixel
        p[2 * 5 + 2] = BLACK;  // interior pixel is not a border pixel

        assertArrayEquals(new int[0], svc_ninePatchRules.stretchDivs(p, 5, 5, true));
        assertArrayEquals(new int[0], svc_ninePatchRules.stretchDivs(p, 5, 5, false));
        assertArrayEquals(new int[4], svc_ninePatchRules.inferPadding(p, 5, 5));

        for (int x = 1; x <= 3; x++) p[x] = BLACK;
        assertArrayEquals(new int[]{0, 3}, svc_ninePatchRules.stretchDivs(p, 5, 5, true));
    }

    @Test
    public void paddingComputedFromBottomAndRightBorders() {
        int[] p = grid(5, 5, TRANSPARENT);
        p[4 * 5 + 2] = BLACK;  // bottom border x=2 -> left=1, right=1
        p[1 * 5 + 4] = BLACK;  // right border y=1..2 -> top=0, bottom=1
        p[2 * 5 + 4] = BLACK;

        int[] padding = svc_ninePatchRules.inferPadding(p, 5, 5);
        assertArrayEquals(new int[]{1, 1, 0, 1}, padding);

        // Interior bitmap is 3x3; content box covers interior x=1, y=0..1.
        assertArrayEquals(new int[]{1, 0, 2, 2}, svc_ninePatchRules.contentBox(padding, 3, 3));
    }

    @Test
    public void paddingFallsBackToStretchDivsWhenPaddingBordersAreUnmarked() {
        int[] p = grid(5, 5, TRANSPARENT);
        p[1] = BLACK;          // top x=1,2 -> xDivs [0, 2]
        p[2] = BLACK;
        p[2 * 5] = BLACK;      // left y=2,3 -> yDivs [1, 3]
        p[3 * 5] = BLACK;

        assertArrayEquals(new int[]{0, 1, 1, 0}, svc_ninePatchRules.inferPadding(p, 5, 5));
    }

    @Test
    public void pairedDivsDeduplicatesSortsAndRejectsOddCounts() {
        assertArrayEquals(new int[]{1, 2, 5}, svc_ninePatchRules.dedupeSorted(new int[]{1, 1, 2, 2, 2, 5}));
        assertArrayEquals(new int[0], svc_ninePatchRules.dedupeSorted(null));

        int[][] ok = svc_ninePatchRules.pairedDivs(new int[]{10, 4, 10}, new int[]{9, 3});
        assertNotNull(ok);
        assertArrayEquals(new int[]{4, 10}, ok[0]);
        assertArrayEquals(new int[]{3, 9}, ok[1]);

        int[][] collapsedEven = svc_ninePatchRules.pairedDivs(new int[]{4, 4, 10}, new int[0]);
        assertNotNull(collapsedEven);
        assertArrayEquals(new int[]{4, 10}, collapsedEven[0]);

        assertNull(svc_ninePatchRules.pairedDivs(new int[]{4, 10, 20}, new int[]{3, 9}));
        assertNull(svc_ninePatchRules.pairedDivs(new int[]{4, 10}, new int[]{3}));
    }

    @Test
    public void contentBoxAndPaddingValidationBounds() {
        assertArrayEquals(new int[]{1, 2, 4, 3},
                svc_ninePatchRules.contentBox(new int[]{1, 1, 2, 2}, 5, 5));
        assertNull(svc_ninePatchRules.contentBox(new int[]{3, 2, 0, 0}, 5, 5));
        assertNull(svc_ninePatchRules.contentBox(new int[]{-1, 0, 0, 0}, 5, 5));
        assertNull(svc_ninePatchRules.contentBox(new int[]{0, 0, -2, 0}, 5, 5));
        assertNull(svc_ninePatchRules.contentBox(new int[]{0, Integer.MIN_VALUE, 0, 0}, 5, 5));
        assertNull(svc_ninePatchRules.contentBox(null, 5, 5));
        assertNull(svc_ninePatchRules.contentBox(new int[3], 5, 5));

        assertTrue(svc_ninePatchRules.isPaddingValid(0, 0, 0, 0, 5, 5));
        assertTrue(svc_ninePatchRules.isPaddingValid(1, 1, 1, 1, 5, 5));
        assertFalse(svc_ninePatchRules.isPaddingValid(2, 3, 0, 0, 5, 5));
        assertFalse(svc_ninePatchRules.isPaddingValid(0, 0, 3, 2, 5, 5));
        assertFalse(svc_ninePatchRules.isPaddingValid(-1, 0, 0, 0, 5, 5));
        assertFalse(svc_ninePatchRules.isPaddingValid(Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0, 5, 5));
    }

    @Test
    public void invalidDimensionsAndShortBuffersAreProtected() {
        assertArrayEquals(new int[0], svc_ninePatchRules.stretchDivs(null, 5, 5, true));
        assertArrayEquals(new int[0], svc_ninePatchRules.stretchDivs(new int[10], 2, 5, true));
        assertArrayEquals(new int[0], svc_ninePatchRules.stretchDivs(new int[10], 5, 2, false));
        assertArrayEquals(new int[0], svc_ninePatchRules.stretchDivs(new int[10], 5, 5, true));
        assertArrayEquals(new int[0], svc_ninePatchRules.stretchDivs(new int[10], -5, 5, true));
        assertArrayEquals(new int[0], svc_ninePatchRules.stretchDivs(
                new int[10], Integer.MAX_VALUE, Integer.MAX_VALUE, true));

        assertArrayEquals(new int[4], svc_ninePatchRules.inferPadding(null, 5, 5));
        assertArrayEquals(new int[4], svc_ninePatchRules.inferPadding(new int[8], 3, 3));
        assertArrayEquals(new int[4], svc_ninePatchRules.inferPadding(new int[4], 2, 2));
    }

    private static int[] grid(int width, int height, int fill) {
        int[] p = new int[width * height];
        Arrays.fill(p, fill);
        return p;
    }
}
