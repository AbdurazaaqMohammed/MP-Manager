package io.github.abdurazaaqmohammed.ui.editor.diff;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasView.PaneLine;

/** Unit tests for the pure column geometry used by canvas text selection. */
public class DiffSelectionColumnTest {

    private static final float CHAR_W = 10f;
    private static final float ROW_H = 20f;

    private static DiffSelectionColumn wrapped(String text, float left, float right) {
        List<PaneLine> lines = List.of(new PaneLine(text, 1));
        int rows = (text.length() + 7) / 8;
        int[] startRows = new int[lines.size() + 1];
        for (int i = 1; i < startRows.length; i++) startRows[i] = i * rows;
        return new DiffSelectionColumn(lines, startRows, left, right, left + 4f,
                CHAR_W, ROW_H, 0f, true, 8, 0f, 4f, right - left);
    }

    private static DiffSelectionColumn unwrapped(String text, float left, float right,
                                                  float scrollX) {
        List<PaneLine> lines = List.of(new PaneLine(text, 1));
        return new DiffSelectionColumn(lines, new int[]{0, 1}, left, right,
                left + 4f, CHAR_W, ROW_H, 0f, false, 8, scrollX, 4f, right - left);
    }

    @Test
    public void columnBoundsAreExclusive() {
        DiffSelectionColumn left = wrapped("abcdefgh", 0f, 500f);
        DiffSelectionColumn right = wrapped("abcdefgh", 560f, 1000f);
        assertTrue(left.containsX(490f));
        assertFalse(left.containsX(570f));
        assertTrue(right.containsX(570f));
        assertFalse(right.containsX(490f));
        // A small extension keeps the teardrop reachable without owning the other column.
        assertTrue(left.containsX(510f, 20f));
        assertFalse(left.containsX(540f, 20f));
        assertFalse(right.containsX(530f, 20f));
    }

    @Test
    public void columnOwnershipIsStricterThanOffsetClamp() {
        DiffSelectionColumn left = wrapped("abcdefgh", 0f, 500f);
        assertFalse(left.containsX(700f, 0f));
        assertNotNull(left.offsetAt(700f, 10f));
    }

    @Test
    public void offsetAtClampsToColumn() {
        DiffSelectionColumn col = wrapped("abcdefgh", 0f, 500f);
        DualDiffCanvasSelectionPos below = col.offsetAt(-500f, 10f);
        assertNotNull(below);
        assertEquals(0, below.offset);
        DualDiffCanvasSelectionPos far = col.offsetAt(5000f, 10f);
        assertNotNull(far);
        assertEquals(8, far.offset);
        DualDiffCanvasSelectionPos near = col.offsetAt(4f + 2f * CHAR_W, 10f);
        assertNotNull(near);
        assertEquals(2, near.offset);
    }

    @Test
    public void lineGeometrySplitsWrappedRows() {
        DiffSelectionColumn col = wrapped("abcdefghijklmnop", 0f, 500f);
        assertEquals(2, col.totalRows());
        assertNotNull(col.lineGeometry(0));
        assertEquals(0f, col.lineGeometry(0)[0], 0.01f);
        assertEquals(8f, col.lineGeometry(0)[1], 0.01f);
        assertEquals(8f, col.lineGeometry(1)[0], 0.01f);
        assertEquals(16f, col.lineGeometry(1)[1], 0.01f);
    }

    @Test
    public void pointAtAndOffsetAtAgree() {
        DiffSelectionColumn col = wrapped("abcdefgh", 0f, 500f);
        float[] p = col.pointAt(new DualDiffCanvasSelectionPos(0, 0, 3));
        assertNotNull(p);
        assertEquals(4f + 3f * CHAR_W, p[0], 0.01f);
        DualDiffCanvasSelectionPos back = col.offsetAt(p[0], p[1] + 1f);
        assertNotNull(back);
        assertEquals(3, back.offset);
    }

    @Test
    public void horizontalScrollMovesVisibleSlice() {
        DiffSelectionColumn col = unwrapped("abcdefghijklmnop", 0f, 200f, 100f);
        assertNotNull(col.lineGeometry(0));
        int start = (int) col.lineGeometry(0)[0];
        assertTrue("visible slice follows scrollX=" + start, start >= 7);
        DualDiffCanvasSelectionPos pos = col.offsetAt(4f, 10f);
        assertNotNull(pos);
        assertTrue(pos.offset >= start);
    }

    @Test
    public void emptyColumnIsInert() {
        DiffSelectionColumn col = new DiffSelectionColumn(List.of(), new int[]{0},
                0f, 100f, 4f, CHAR_W, ROW_H, 0f, true, 8, 0f, 4f, 100f);
        assertTrue(col.isEmpty());
        assertEquals(0, col.totalRows());
        assertNull(col.offsetAt(10f, 10f));
        assertNull(col.pointAt(new DualDiffCanvasSelectionPos(0, 0, 0)));
        assertNull(col.lineGeometry(0));
    }

    @Test
    public void pointAtHidesWhenTipLeavesColumn() {
        DiffSelectionColumn col = unwrapped("abcdefghijklmnop", 0f, 100f, 100f);
        assertNull(col.pointAt(new DualDiffCanvasSelectionPos(0, 0, 30)));
    }

    @Test
    public void handleTipMatchesSelectionBoundary() {
        DiffSelectionColumn col = unwrapped("abcdefghijklmnop", 0f, 100f, 100f);
        float[] q = col.pointAt(new DualDiffCanvasSelectionPos(0, 0, 10));
        assertNotNull(q);
        assertEquals(4f, q[0], 0.01f);
    }

    @Test
    public void horizontalEdgeScrollIsPureAndBounded() {
        DiffSelectionColumn col = unwrapped("abcdefghijklmnop", 0f, 200f, 100f);
        assertTrue(col.edgeScrollDeltaX(2f, 48f, 14f) < 0);
        assertTrue(col.edgeScrollDeltaX(198f, 48f, 14f) > 0);
        assertEquals(0, col.edgeScrollDeltaX(100f, 48f, 14f));
        DiffSelectionColumn wrappedCol = wrapped("abcdefgh", 0f, 200f);
        assertEquals(0, wrappedCol.edgeScrollDeltaX(2f, 48f, 14f));
    }

    @Test
    public void hitTestPrefersNearerHandleAndIgnoredOutsideColumn() {
        float[] start = new float[]{100f, 40f, 60f};
        float[] end = new float[]{140f, 40f, 60f};
        float radius = 40f;
        assertEquals(DualDiffCanvasSelectionHitTest.HIT_START,
                DualDiffCanvasSelectionHitTest.nearest(90f, 75f, start, end, 10f, radius, 1000f));
        assertEquals(DualDiffCanvasSelectionHitTest.HIT_END,
                DualDiffCanvasSelectionHitTest.nearest(150f, 75f, start, end, 10f, radius, 1000f));
        assertEquals(DualDiffCanvasSelectionHitTest.HIT_NONE,
                DualDiffCanvasSelectionHitTest.nearest(900f, 75f, start, end, 10f, radius, 1000f));
        assertFalse(DualDiffCanvasSelectionHitTest.visible(new float[]{0f, -100f, -80f}, 1000f));
    }
}
