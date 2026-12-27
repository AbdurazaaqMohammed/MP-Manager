package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;

/**
 * Device acceptance for matrix item 12: changing the editor font must not
 * modify the document text, the undo history, or the dirty state.
 * The test drives the same preference path as returning from the editor
 * settings screen (font_type in editor_prefs plus applyPreferences).
 * Compiled only; device execution is lane V1 after the wiring slice lands.
 */
public class DexEditorFontChangeDeviceTest {

    private final DexEditorDeviceTestSupport support = new DexEditorDeviceTestSupport();
    private SharedPreferences editorPrefs;
    private String fontTypeBefore;

    @Before public void setUp() throws Exception {
        support.setUp();
        editorPrefs = support.context.getSharedPreferences("editor_prefs", Context.MODE_PRIVATE);
        fontTypeBefore = editorPrefs.getString("font_type", "normal");
    }

    @After public void tearDown() throws Exception {
        editorPrefs.edit().putString("font_type", fontTypeBefore).commit();
        support.tearDown();
    }

    @Test public void fontChangeKeepsDocumentAndUndoHistory() throws Exception {
        UnifiedEditorFragment fragment = support.openFooClass();
        String original = support.editorText(fragment);

        support.instrumentation.runOnMainSync(
                () -> fragment.getEditor().getText().insert(0, 0, "# lane-d1-edit\n"));
        String edited = "# lane-d1-edit\n" + original;
        support.pollUntil(() -> edited.equals(textOf(fragment)), "Edit visible in editor");
        assertTrue("Tab dirty after edit", tabModified());

        // Same change a returning user brings back from the settings screen.
        String flipped = "normal".equals(fontTypeBefore) ? "monospace" : "normal";
        editorPrefs.edit().putString("font_type", flipped).commit();
        support.instrumentation.runOnMainSync(fragment::applyPreferences);

        assertTrue("Font change keeps the edited text", edited.equals(textOf(fragment)));
        assertTrue("Font change keeps the dirty state", tabModified());

        support.performToolbarAction(R.id.undo);
        support.pollUntil(() -> original.equals(textOf(fragment)),
                "Undo still restores the original text after the font change");
        assertFalse("Undo removed the edit", edited.equals(textOf(fragment)));
    }

    private String textOf(UnifiedEditorFragment fragment) {
        try {
            return support.editorText(fragment);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private boolean tabModified() throws Exception {
        boolean[] value = {false};
        support.instrumentation.runOnMainSync(() -> {
            DexEditorActivity.EditorTab tab = support.activity.getTabForClassName("com/example/Foo");
            value[0] = tab != null && tab.isModified;
        });
        return value[0];
    }
}
