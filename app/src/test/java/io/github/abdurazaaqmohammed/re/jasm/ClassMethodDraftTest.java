package io.github.abdurazaaqmohammed.re.jasm;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.re.jasm.ClassMethodDraft;

public class ClassMethodDraftTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void saveCommitsSnapshotAndDiscardRestoresSavedBaseline() {
        ClassMethodDraft draft = new ClassMethodDraft("original");
        draft.edit("first edit");
        assertTrue(draft.dirty());
        draft.saved("first edit");
        assertFalse(draft.dirty());
        draft.edit("second edit");
        draft.discard();
        assertEquals("first edit", draft.text());
        assertFalse(draft.dirty());
    }

    @Test public void failedSaveAndRecreationKeepDraftSeparateFromDiscardBaseline() throws Exception {
        ClassMethodDraft draft = new ClassMethodDraft("original\ud800");
        draft.edit("unsaved # literal\udfff".repeat(6000));
        File file = temp.newFile("draft");
        draft.writeTo(file);
        ClassMethodDraft restored = ClassMethodDraft.readFrom(file);
        assertEquals(draft.text(), restored.text());
        assertTrue(restored.dirty());
        // A failed save never calls saved(); recreation must keep that baseline.
        restored.discard();
        assertEquals("original\ud800", restored.text());
        assertFalse(restored.dirty());
    }

    @Test public void saveCompletionCannotClearNewerEdits() {
        ClassMethodDraft draft = new ClassMethodDraft("original");
        draft.edit("save snapshot");
        String snapshot = draft.text();
        draft.edit("newer edit");
        draft.saved(snapshot);
        assertTrue(draft.dirty());
        assertEquals("newer edit", draft.text());
        draft.discard();
        assertEquals("save snapshot", draft.text());
    }
}
