package io.github.abdurazaaqmohammed.ui.editor.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.domain.editor.EditBatch;
import io.github.abdurazaaqmohammed.domain.editor.TextEdit;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * JVM checks for the Sora event coalescer. The coalescer is pure Java, so
 * these tests need no Android runtime. The CodeEditor-touching binding
 * shell needs a device and is verified separately.
 */
public class ContentEventCoalescerTest {

    private static ContentEventCoalescer replaceUnit(ContentEventCoalescer c,
            long delStart, long delEnd, long insertStart, String text) {
        c.onBeforeReplace();
        if (delEnd > delStart) {
            c.onDelete(delStart, delEnd);
        }
        c.onInsert(insertStart, text);
        return c;
    }

    @Test
    public void plainInsertBecomesOneInsertEdit() {
        ContentEventCoalescer c = new ContentEventCoalescer();
        c.onInsert(5L, "abc");
        assertTrue(c.isIdle());
        assertEquals(Collections.singletonList(TextEdit.replace(5L, 5L, "abc")),
                c.takeEdits());
    }

    @Test
    public void replaceUnitMergesDeleteAndInsert() {
        ContentEventCoalescer c = new ContentEventCoalescer();
        replaceUnit(c, 10L, 13L, 10L, "xy");
        assertTrue(c.isIdle());
        assertEquals(Collections.singletonList(TextEdit.replace(10L, 13L, "xy")),
                c.takeEdits());
    }

    @Test
    public void pureDeleteThroughBeforeReplaceBecomesOneDeleteEdit() {
        ContentEventCoalescer c = new ContentEventCoalescer();
        c.onBeforeReplace();
        c.onDelete(4L, 9L);
        // A pure delete keeps the unit open until the closing insert.
        assertFalse(c.isIdle());
        assertEquals(Collections.singletonList(TextEdit.replace(4L, 9L, "")),
                c.takeEdits());
    }

    @Test
    public void replaceAllSequenceFoldsToOriginCoordinates() {
        // "hello world": unit 1 replaces "hello" (0..5) with "hi" (net -3),
        // unit 2 replaces "world", reported at 2..7 in event coordinates.
        ContentEventCoalescer c = new ContentEventCoalescer();
        replaceUnit(c, 0L, 5L, 0L, "hi");
        replaceUnit(c, 2L, 7L, 2L, "friend");
        List<TextEdit> edits = c.takeEdits();
        assertEquals(Arrays.asList(
                TextEdit.replace(0L, 5L, "hi"),
                TextEdit.replace(5L, 10L, "friend")), edits);
        // The translated batch must satisfy kernel order validation.
        EditBatch.of(0L, edits);
    }

    @Test
    public void rapidInsertUnitsStackInOrder() {
        // Successive inserts at one document point arrive at event coords
        // 0, 2, 4 (each after the previous). They fold into one insert,
        // because the kernel batch forbids two inserts at one point.
        ContentEventCoalescer c = new ContentEventCoalescer();
        c.onInsert(0L, "ab");
        c.onInsert(2L, "cd");
        c.onInsert(4L, "e");
        List<TextEdit> edits = c.takeEdits();
        assertEquals(Collections.singletonList(TextEdit.replace(0L, 0L, "abcde")),
                edits);
        EditBatch.of(0L, edits);
    }

    @Test
    public void deleteThenInsertAtDifferentOriginsStaysTwoEdits() {
        // Replace unit edge: delete at one spot, insert at another. The
        // unit closes at afterInsert and the delete carries no insert.
        ContentEventCoalescer c = new ContentEventCoalescer();
        c.onBeforeReplace();
        c.onDelete(8L, 11L);
        c.onInsert(12L, "z");
        assertTrue(c.isIdle());
        List<TextEdit> edits = c.takeEdits();
        assertEquals(Arrays.asList(
                TextEdit.replace(8L, 11L, ""),
                TextEdit.replace(12L, 12L, "z")), edits);
    }

    @Test
    public void danglingDeleteFlushesAtNextUnitStart() {
        // A pure delete whose closing insert never arrived flushes at the
        // next unit start. That flush shifts later event coordinates: an
        // insert reported at event coord 6 sits at origin 9.
        ContentEventCoalescer c = new ContentEventCoalescer();
        c.onBeforeReplace();
        c.onDelete(3L, 6L);
        assertFalse(c.isIdle());
        c.onBeforeReplace();
        c.onDelete(6L, 6L);
        c.onInsert(6L, "q");
        assertEquals(Arrays.asList(
                TextEdit.replace(3L, 6L, ""),
                TextEdit.replace(9L, 9L, "q")), c.takeEdits());
    }

    @Test
    public void crlfTextKeepsRawLengthsAndOffsets() {
        // Offsets count both CR and LF. The coalescer must not normalize
        // line separators: lengths stay raw char counts.
        ContentEventCoalescer c = new ContentEventCoalescer();
        replaceUnit(c, 7L, 18L, 7L, "first\r\nsecond\r\n");
        assertEquals(Collections.singletonList(
                TextEdit.replace(7L, 18L, "first\r\nsecond\r\n")), c.takeEdits());
    }

    @Test
    public void crlfReplaceAllKeepsCrLfInTranslation() {
        // "a\r\nb\r\n": replace line 1 (0..3) with "x" (net -2), then the
        // second line reports at 1..4 in event coordinates, which maps to
        // 3..6 at batch origin.
        ContentEventCoalescer c = new ContentEventCoalescer();
        replaceUnit(c, 0L, 3L, 0L, "x");
        replaceUnit(c, 1L, 4L, 1L, "y");
        List<TextEdit> edits = c.takeEdits();
        assertEquals(Arrays.asList(
                TextEdit.replace(0L, 3L, "x"),
                TextEdit.replace(3L, 6L, "y")), edits);
        EditBatch.of(0L, edits);
    }

    @Test
    public void takeEditsResetsShiftForNextBatch() {
        ContentEventCoalescer c = new ContentEventCoalescer();
        replaceUnit(c, 0L, 5L, 0L, "hi");
        c.takeEdits();
        // After take, the next event sequence starts at shift zero.
        replaceUnit(c, 4L, 8L, 4L, "tail");
        assertEquals(Collections.singletonList(
                TextEdit.replace(4L, 8L, "tail")), c.takeEdits());
    }

    @Test
    public void resetDiscardsPendingUnit() {
        ContentEventCoalescer c = new ContentEventCoalescer();
        c.onBeforeReplace();
        c.onDelete(2L, 4L);
        c.reset();
        assertTrue(c.isIdle());
        assertTrue(c.takeEdits().isEmpty());
    }

    @Test
    public void emptyInsertClosesUnitWithoutEdit() {
        // Sora always dispatches afterInsert, even with empty text.
        ContentEventCoalescer c = new ContentEventCoalescer();
        c.onBeforeReplace();
        c.onDelete(2L, 5L);
        c.onInsert(2L, "");
        assertTrue(c.isIdle());
        assertEquals(Collections.singletonList(TextEdit.replace(2L, 5L, "")),
                c.takeEdits());
    }

    @Test
    public void emptyRangeDeleteFiresNothingSoNoEdit() {
        // Content.delete on an empty range dispatches no event at all, so
        // a delete at one point only never becomes an edit.
        ContentEventCoalescer c = new ContentEventCoalescer();
        c.onDelete(1L, 1L);
        assertTrue(c.isIdle());
        assertTrue(c.takeEdits().isEmpty());
    }

    @Test
    public void translatedBatchAppliesAgainstKernelOrderRules() {
        // Many mixed units must produce one valid ascending batch.
        ContentEventCoalescer c = new ContentEventCoalescer();
        c.onInsert(0L, "head ");
        replaceUnit(c, 10L, 15L, 10L, "middle");
        c.onBeforeReplace();
        c.onDelete(16L, 21L);
        c.onInsert(16L, "tail");
        List<TextEdit> edits = c.takeEdits();
        assertEquals(3, edits.size());
        EditBatch batch = EditBatch.of(7L, edits);
        assertEquals(3, batch.edits().size());
        assertFalse(batch.isEmpty());
    }
}
