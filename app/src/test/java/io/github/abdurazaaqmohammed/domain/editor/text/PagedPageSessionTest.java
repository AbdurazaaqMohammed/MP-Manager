package io.github.abdurazaaqmohammed.domain.editor.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.text.PagedPageSession;

public class PagedPageSessionTest {

    @Test
    public void startsCleanWithZeroRevision() {
        PagedPageSession session = new PagedPageSession(3);
        assertEquals(3, session.pageIndex());
        assertEquals(0L, session.revision());
        assertEquals(0L, session.savedRevision());
        assertFalse(session.isDirty());
    }

    @Test
    public void notePageEditMakesDirtyUntilMarkSaved() {
        PagedPageSession session = new PagedPageSession(0);
        session.notePageEdit();
        assertEquals(1L, session.revision());
        assertTrue(session.isDirty());

        session.notePageEdit();
        assertEquals(2L, session.revision());
        assertTrue(session.isDirty());

        session.markSaved();
        assertEquals(2L, session.savedRevision());
        assertFalse(session.isDirty());
    }

    @Test
    public void markSavedIsForwardOnly() {
        PagedPageSession session = new PagedPageSession(1);
        session.notePageEdit();
        session.markSaved();
        session.notePageEdit();
        session.markSaved();
        assertEquals(2L, session.savedRevision());
        session.notePageEdit();
        assertEquals(3L, session.revision());
        assertTrue(session.isDirty());
        assertEquals(2L, session.savedRevision());
    }
}
