package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.*;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;

/** Checks whole-document replacement through the real editor binding and business history. */
public class UndoPreservingReplaceInstrumentedTest {
    private static final String TEXT_A = "class A {\n}\n";
    private static final String TEXT_B = "class B {\n}\n";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private TextEditorActivity activity;
    private UnifiedEditorFragment fragment;
    private File fixture;

    @Before public void openEditor() throws Exception {
        Context context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        fixture = File.createTempFile("undo-replace-", ".txt", context.getFilesDir());
        try (FileOutputStream output = new FileOutputStream(fixture)) {
            output.write(TEXT_A.getBytes(StandardCharsets.UTF_8));
        }
        activity = (TextEditorActivity) instrumentation.startActivitySync(
                new Intent(context, TextEditorActivity.class)
                        .putExtra("path", fixture.getAbsolutePath()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<UnifiedEditorFragment> ready = new AtomicReference<>();
            runSync(() -> {
                Object candidate = activity.getSupportFragmentManager().findFragmentById(R.id.editor_container);
                if (candidate instanceof UnifiedEditorFragment editor
                        && editor.editorSession() != null && activity.supportsAxmlMode()
                        && TEXT_A.equals(editor.getCode())) ready.set(editor);
            });
            if (ready.get() != null) { fragment = ready.get(); return; }
            SystemClock.sleep(50);
        }
        fail("Editor session did not load the fixture");
    }

    @After public void closeEditor() {
        runSync(() -> { if (activity != null) activity.finish(); });
        instrumentation.waitForIdleSync();
        if (fixture != null) fixture.delete();
    }

    private void runSync(Runnable action) { instrumentation.runOnMainSync(action); }

    private void assertText(String expected) {
        runSync(() -> {
            assertEquals(expected, fragment.getCode());
            var snapshot = fragment.editorSession().document().snapshot();
            assertEquals(expected, snapshot.region(0, snapshot.length()).toString());
        });
    }

    @Test public void replaceWritesNewTextAcrossWholeDocument() {
        runSync(() -> {
            assertTrue(fragment.replaceTextUndoable(TEXT_B));
            assertTrue(fragment.isBusinessDirty());
        });
        assertText(TEXT_B);
    }

    @Test public void replaceRecordsOneUndoEntryThatRestoresOriginalText() {
        runSync(() -> {
            assertTrue(fragment.replaceTextUndoable(TEXT_B));
            assertTrue(fragment.undoFromBusiness());
            assertFalse(fragment.canUndoFromBusiness());
            assertTrue("Undo advances the document revision", fragment.isBusinessDirty());
        });
        assertText(TEXT_A);
    }

    @Test public void replaceWithEqualTextPushesNoUndoEntry() {
        runSync(() -> {
            assertTrue(fragment.replaceTextUndoable(TEXT_B));
            assertTrue(fragment.undoFromBusiness());
            assertTrue(fragment.redoFromBusiness());
            assertFalse(fragment.replaceTextUndoable(TEXT_B));
            assertTrue(fragment.undoFromBusiness());
            assertFalse(fragment.canUndoFromBusiness());
        });
        assertText(TEXT_A);
    }

    @Test public void replaceWithNullTextDoesNotChangeDocument() {
        runSync(() -> {
            assertFalse(fragment.replaceTextUndoable(null));
            assertFalse(fragment.canUndoFromBusiness());
            assertFalse(fragment.isBusinessDirty());
        });
        assertText(TEXT_A);
    }
}
