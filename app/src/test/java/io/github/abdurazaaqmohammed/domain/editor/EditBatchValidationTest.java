package io.github.abdurazaaqmohammed.domain.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import io.github.abdu.domain.editor.DocumentId;
import io.github.abdu.domain.editor.DocumentSnapshot;
import io.github.abdu.domain.editor.EditBatch;
import io.github.abdu.domain.editor.EditorDocumentImpl;
import io.github.abdu.domain.editor.EditorSessionImpl;
import io.github.abdu.domain.editor.TextEdit;

/**
 * Pure-data checks for EditBatch and TextEdit: ordering, non-overlap,
 * immutability, and value semantics.
 */
public class EditBatchValidationTest {

    @Test
    public void outOfOrderEditsThrow() {
        try {
            EditBatch.of(0L, Arrays.asList(
                    TextEdit.replace(5, 6, "b"),
                    TextEdit.replace(0, 1, "a")));
            fail("Out-of-order edits must throw");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    @Test
    public void overlappingEditsThrow() {
        try {
            EditBatch.of(0L, Arrays.asList(
                    TextEdit.replace(0, 5, "a"),
                    TextEdit.replace(4, 7, "b")));
            fail("Overlapping edits must throw");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    @Test
    public void adjacentEditsAreValid() {
        EditBatch batch = EditBatch.of(0L, Arrays.asList(
                TextEdit.replace(0, 3, "a"),
                TextEdit.replace(3, 6, "b")));
        assertEquals(2, batch.edits().size());
        assertFalse(batch.isEmpty());
    }

    @Test
    public void twoInsertsAtSameOffsetThrow() {
        try {
            EditBatch.of(0L, Arrays.asList(
                    TextEdit.replace(3, 3, "a"),
                    TextEdit.replace(3, 3, "b")));
            fail("Two edits at the same offset are ambiguous and must throw");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    @Test
    public void insertThenReplaceAtBoundaryIsValid() {
        EditBatch batch = EditBatch.of(0L, Arrays.asList(
                TextEdit.replace(3, 3, "a"),
                TextEdit.replace(3, 6, "b")));
        assertEquals(2, batch.edits().size());
    }

    @Test
    public void replaceThenInsertAtItsEndIsValid() {
        EditBatch batch = EditBatch.of(0L, Arrays.asList(
                TextEdit.replace(0, 3, "abc"),
                TextEdit.replace(3, 3, "d")));
        assertEquals(2, batch.edits().size());
    }

    @Test
    public void nullEditListThrows() {
        try {
            EditBatch.of(0L, null);
            fail("Null edit list must throw");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    @Test
    public void editsListIsImmutable() {
        EditBatch batch = EditBatch.of(0L, Collections.singletonList(
                TextEdit.replace(0, 1, "a")));
        try {
            batch.edits().add(TextEdit.replace(9, 9, "x"));
            fail("Edits list must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected.
        }
    }

    @Test
    public void emptyBatchConstantBehaves() {
        assertTrue(EditBatch.EMPTY.isEmpty());
        assertTrue(EditBatch.EMPTY.edits().isEmpty());
        assertEquals(0L, EditBatch.EMPTY.baseRevision());
        assertEquals(0, EditBatch.EMPTY.edits().size());
    }

    @Test
    public void textEditValueSemantics() {
        TextEdit a = TextEdit.replace(1, 2, "x");
        TextEdit b = TextEdit.replace(1, 2, "x");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, TextEdit.replace(1, 2, "y"));
        assertNotEquals(a, TextEdit.replace(1, 3, "x"));
        assertEquals(1, a.start());
        assertEquals(2, a.end());
        assertEquals("x", a.replacement().toString());
    }

    @Test
    public void invertedOrNegativeRangeThrows() {
        try {
            TextEdit.replace(2, 1, "x");
            fail("Inverted range must throw");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
        try {
            TextEdit.replace(-1, 0, "x");
            fail("Negative start must throw");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    @Test
    public void documentIdValueSemantics() {
        DocumentId a = new DocumentId("dex:classes.dex");
        DocumentId b = new DocumentId("dex:classes.dex");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, new DocumentId("dex:classes2.dex"));
    }

    @Test
    public void snapshotRegionAccessAndBounds() {
        EditorDocumentImpl doc = new EditorDocumentImpl(new DocumentId("snap"), "hello");
        DocumentSnapshot snapshot = doc.snapshot();
        assertEquals(0L, snapshot.revision());
        assertEquals(5L, snapshot.length());
        assertEquals("ell", snapshot.region(1, 4).toString());
        try {
            snapshot.region(3, 9);
            fail("Out-of-bounds region must throw");
        } catch (IndexOutOfBoundsException expected) {
            // Expected.
        }
        // The snapshot stays stable when the document changes.
        doc.noteOutOfHistoryChange();
        assertEquals(0L, snapshot.revision());
        assertEquals("hello", snapshot.region(0, 5).toString());
    }

    @Test
    public void textBufferRegionReadsMatch() {
        EditorDocumentImpl doc = new EditorDocumentImpl(new DocumentId("buf"), "abcdef");
        EditorSessionImpl session = new EditorSessionImpl(doc);
        session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 1, "X"))));
        assertEquals("Xbcdef", doc.text().region(0, 6).toString());
        assertEquals(6L, doc.text().length());
    }
}
