package io.github.abdurazaaqmohammed.re.jasm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.re.jasm.ClassArchiveEditSession;

/** Verifies when a class edit turns into an archive write-back request. */
public class ClassArchiveEditSessionTest {

    @Test
    public void plainFileNeverReturnsWriteBack() {
        ClassArchiveEditSession session = new ClassArchiveEditSession(null, null);
        assertFalse(session.hasArchiveContext());
        session.markModified();
        assertTrue(session.isModified());
        assertFalse(session.shouldReturnWriteBack());
    }

    @Test
    public void emptyExtrasCountAsPlainFile() {
        ClassArchiveEditSession session = new ClassArchiveEditSession("", "");
        assertFalse(session.hasArchiveContext());
        assertNull(session.zipPath());
        assertNull(session.entryPath());
        session.markModified();
        assertFalse(session.shouldReturnWriteBack());
    }

    @Test
    public void partialArchiveContextIsNotEnough() {
        ClassArchiveEditSession zipOnly = new ClassArchiveEditSession("/tmp/a.zip", null);
        zipOnly.markModified();
        assertFalse(zipOnly.shouldReturnWriteBack());
        ClassArchiveEditSession entryOnly = new ClassArchiveEditSession(null, "classes/A.class");
        entryOnly.markModified();
        assertFalse(entryOnly.shouldReturnWriteBack());
    }

    @Test
    public void completeContextWaitsForASave() {
        ClassArchiveEditSession session =
                new ClassArchiveEditSession("/tmp/a.zip", "classes/A.class");
        assertTrue(session.hasArchiveContext());
        assertFalse(session.isModified());
        assertFalse(session.shouldReturnWriteBack());
        session.markModified();
        assertTrue(session.shouldReturnWriteBack());
        assertEquals("/tmp/a.zip", session.zipPath());
        assertEquals("classes/A.class", session.entryPath());
    }

    @Test
    public void repeatedSavesKeepTheRequest() {
        ClassArchiveEditSession session =
                new ClassArchiveEditSession("/tmp/a.zip", "classes/A.class");
        session.markModified();
        session.markModified();
        assertTrue(session.shouldReturnWriteBack());
    }
}
