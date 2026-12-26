package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Instrumented coverage for UnifiedEditorFragment.replaceWholeDocument(CodeEditor, CharSequence).
 *
 * The helper must replace the whole document with one Content.replace inside
 * beginBatchEdit/endBatchEdit, so the Sora undo stack records exactly one
 * entry, and must push no entry when the new text equals the current text.
 */
public class UndoPreservingReplaceInstrumentedTest {

    private static final String TEXT_A = "class A {\n}\n";
    private static final String TEXT_B = "class B {\n}\n";

    private CodeEditor newEditorSync() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AtomicReference<CodeEditor> ref = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> ref.set(new CodeEditor(context)));
        return ref.get();
    }

    private String textSync(CodeEditor editor) {
        AtomicReference<String> ref = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> ref.set(editor.getText().toString()));
        return ref.get();
    }

    private void runSync(Runnable action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action::run);
    }

    @Test
    public void replaceWritesNewTextAcrossWholeDocument() {
        CodeEditor editor = newEditorSync();
        runSync(() -> {
            editor.setText(TEXT_A);
            UnifiedEditorFragment.replaceWholeDocument(editor, TEXT_B);
        });
        assertEquals(TEXT_B, textSync(editor));
    }

    @Test
    public void replaceRecordsOneUndoEntryThatRestoresOriginalText() {
        CodeEditor editor = newEditorSync();
        runSync(() -> {
            editor.setText(TEXT_A);
            UnifiedEditorFragment.replaceWholeDocument(editor, TEXT_B);
            editor.undo();
        });
        assertEquals(TEXT_A, textSync(editor));
    }

    @Test
    public void replaceWithEqualTextPushesNoUndoEntry() {
        CodeEditor editor = newEditorSync();
        runSync(() -> {
            editor.setText(TEXT_A);
            UnifiedEditorFragment.replaceWholeDocument(editor, TEXT_B);
            editor.undo();
            editor.redo();
            // No-op call: the text already equals TEXT_B, so no entry.
            UnifiedEditorFragment.replaceWholeDocument(editor, TEXT_B);
            // This single undo must land on TEXT_A, not consume the no-op.
            editor.undo();
        });
        assertEquals(TEXT_A, textSync(editor));
    }

    @Test
    public void replaceWithNullEditorDoesNotThrow() {
        UnifiedEditorFragment.replaceWholeDocument(null, "x");
    }
}
