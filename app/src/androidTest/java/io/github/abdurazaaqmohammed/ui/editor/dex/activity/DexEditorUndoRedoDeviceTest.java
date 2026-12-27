package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;

/**
 * Device acceptance (matrix item 11 plus the undo/redo core of item 5).
 * The smali editor must restore the exact text on undo, reapply it on
 * redo, and keep that undo history across Activity recreation.
 * Compiled only; device execution is lane V1 after the wiring slice lands.
 */
public class DexEditorUndoRedoDeviceTest {

    private final DexEditorDeviceTestSupport support = new DexEditorDeviceTestSupport();

    @Before public void setUp() throws Exception {
        support.setUp();
    }

    @After public void tearDown() throws Exception {
        support.tearDown();
    }

    @Test public void undoRestoresTextAfterEdit() throws Exception {
        UnifiedEditorFragment fragment = support.openFooClass();
        String original = support.editorText(fragment);
        String edited = "# lane-d1-edit\n" + original;

        support.instrumentation.runOnMainSync(
                () -> fragment.getEditor().getText().insert(0, 0, "# lane-d1-edit\n"));
        support.pollUntil(() -> edited.equals(textOf(fragment)), "Edit visible in editor");

        support.performToolbarAction(R.id.undo);
        support.pollUntil(() -> original.equals(textOf(fragment)), "Undo restores original text");
    }

    @Test public void redoReappliesTextAfterUndo() throws Exception {
        UnifiedEditorFragment fragment = support.openFooClass();
        String original = support.editorText(fragment);
        String edited = "# lane-d1-edit\n" + original;

        support.instrumentation.runOnMainSync(
                () -> fragment.getEditor().getText().insert(0, 0, "# lane-d1-edit\n"));
        support.pollUntil(() -> edited.equals(textOf(fragment)), "Edit visible in editor");
        support.performToolbarAction(R.id.undo);
        support.pollUntil(() -> original.equals(textOf(fragment)), "Undo restores original text");

        support.performToolbarAction(R.id.redo);
        support.pollUntil(() -> edited.equals(textOf(fragment)), "Redo reapplies edit");
    }

    @Test public void undoHistorySurvivesActivityRecreation() throws Exception {
        UnifiedEditorFragment fragment = support.openFooClass();
        String original = support.editorText(fragment);

        support.instrumentation.runOnMainSync(
                () -> fragment.getEditor().getText().insert(0, 0, "# lane-d1-edit\n"));
        support.pollUntil(() -> !original.equals(textOf(fragment)), "Edit visible in editor");
        assertTrue("History recorded before recreation", undoAvailable());

        android.app.Instrumentation.ActivityMonitor monitor = support.instrumentation.addMonitor(
                DexEditorActivity.class.getName(), null, false);
        support.instrumentation.runOnMainSync(() -> support.activity.recreate());
        android.app.Activity recreated =
                support.instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        support.instrumentation.removeMonitor(monitor);
        assertTrue("Activity recreated", recreated instanceof DexEditorActivity);
        support.activity = (DexEditorActivity) recreated;
        support.waitForClassTree();

        UnifiedEditorFragment restored = support.openFooClass();
        support.pollUntil(() -> !original.equals(textOf(restored)),
                "Edited document survives recreation");
        assertTrue("Undo history survives recreation", undoAvailable());

        support.performToolbarAction(R.id.undo);
        support.pollUntil(() -> original.equals(textOf(restored)),
                "Undo after recreation restores original text");
        assertTrue("Redo available after undo", redoAvailable());
    }

    private String textOf(UnifiedEditorFragment fragment) {
        try {
            return support.editorText(fragment);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private boolean undoAvailable() throws Exception {
        boolean[] value = {false};
        support.instrumentation.runOnMainSync(() -> {
            io.github.abdurazaaqmohammed.domain.editor.EditorSession session =
                    support.activity.obtainEditorSession("com/example/Foo", "");
            value[0] = session != null && session.canUndo();
        });
        return value[0];
    }

    private boolean redoAvailable() throws Exception {
        boolean[] value = {false};
        support.instrumentation.runOnMainSync(() -> {
            io.github.abdurazaaqmohammed.domain.editor.EditorSession session =
                    support.activity.obtainEditorSession("com/example/Foo", "");
            value[0] = session != null && session.canRedo();
        });
        return value[0];
    }

}
