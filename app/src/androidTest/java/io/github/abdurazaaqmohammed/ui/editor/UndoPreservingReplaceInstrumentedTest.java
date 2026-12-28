package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicReference;

import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Instrumented coverage for the whole-document replace pattern the editor
 * uses (one Content.replace inside beginBatchEdit/endBatchEdit).
 *
 * The pattern must replace the whole document so the Sora undo stack records
 * exactly one entry, and must push no entry when the new text equals the
 * current text. The seam is local: UnifiedEditorFragment no longer exposes
 * a replaceWholeDocument helper, so the test applies the same pattern the
 * production call sites use.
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

    private static void replaceWholeDocument(CodeEditor editor, String text) {
        if (editor == null) return;
        Content content = editor.getText();
        if (content == null || text == null || text.equals(content.toString())) return;
        int lastLine = content.getLineCount() - 1;
        int lastColumn = content.getColumnCount(lastLine);
        content.beginBatchEdit();
        try {
            content.replace(0, 0, lastLine, lastColumn, text);
        } finally {
            content.endBatchEdit();
        }
    }

    @Test
    public void replaceWritesNewTextAcrossWholeDocument() {
        CodeEditor editor = newEditorSync();
        runSync(() -> {
            editor.setText(TEXT_A);
            replaceWholeDocument(editor, TEXT_B);
        });
        assertEquals(TEXT_B, textSync(editor));
    }

    @Test
    public void replaceRecordsOneUndoEntryThatRestoresOriginalText() {
        CodeEditor editor = newEditorSync();
        runSync(() -> {
            editor.setText(TEXT_A);
            replaceWholeDocument(editor, TEXT_B);
            editor.undo();
        });
        assertEquals(TEXT_A, textSync(editor));
    }

    @Test
    public void replaceWithEqualTextPushesNoUndoEntry() {
        CodeEditor editor = newEditorSync();
        runSync(() -> {
            editor.setText(TEXT_A);
            replaceWholeDocument(editor, TEXT_B);
            editor.undo();
            editor.redo();
            // No-op call: the text already equals TEXT_B, so no entry.
            replaceWholeDocument(editor, TEXT_B);
            // This single undo must land on TEXT_A, not consume the no-op.
            editor.undo();
        });
        assertEquals(TEXT_A, textSync(editor));
    }

    @Test
    public void replaceWithNullEditorDoesNotThrow() {
        replaceWholeDocument(null, "x");
    }
}
