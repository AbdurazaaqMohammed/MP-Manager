package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.text.PagedTextEditorActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Paged-editor dialogs (§8.78 residue, §8.89): the UTF-8 open-failure dialog
 * finishes the activity from OK, and the unsaved-changes back dialog keeps its
 * Save/Discard/Cancel semantics. All four activity dialogs now build via
 * BaseDialog/DialogUtil; this covers the two device-reachable ones.
 */
@SdkSuppress(minSdkVersion = 29)
public class PagedEditorDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<PagedTextEditorActivity> launched = new ArrayList<>();
    private File validFile;
    private File invalidFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        validFile = new File(context.getCacheDir(), "paged_dialogs_valid.txt");
        Files.write(validFile.toPath(), "line one\nline two\nline three\n".getBytes("UTF-8"));
        invalidFile = new File(context.getCacheDir(), "paged_dialogs_invalid.txt");
        Files.write(invalidFile.toPath(), new byte[]{(byte) 0xFF, (byte) 0xFE, 0x41, 0x0A});
    }

    @After public void tearDown() {
        for (PagedTextEditorActivity activity : launched) {
            if (!activity.isDestroyed()) {
                instrumentation.runOnMainSync(activity::finish);
            }
        }
        instrumentation.waitForIdleSync();
        if (validFile != null && validFile.exists()) validFile.delete();
        if (invalidFile != null && invalidFile.exists()) invalidFile.delete();
    }

    @Test public void openFailureDialogOkFinishesActivity() throws Exception {
        PagedTextEditorActivity activity = launch(invalidFile);
        View dialog = pollDialog(activity, context.getString(R.string.paged_editor_title), 30_000);
        assertNotNull("Open-failure dialog shown", dialog);

        TextView message = findText(dialog, context.getString(R.string.paged_editor_utf8_required));
        assertNotNull("UTF-8 guidance shown for invalid input", message);

        clickButton(dialog, android.R.id.button1);
        assertTrue("OK finishes the failed activity", pollDestroyed(activity, 10_000));
    }

    @Test public void unsavedBackDialogCancelKeepsDiscardFinishes() throws Exception {
        PagedTextEditorActivity activity = launch(validFile);
        pollPagedReady(activity, 30_000);

        // Deterministic dirty state (the dialog, not dirty detection, is the
        // surface under test; reflection mirrors NavigationRegressionTest).
        instrumentation.runOnMainSync(() -> {
            try {
                Object fragment = getField(activity, "editorFragment");
                Object editor = fragment.getClass().getMethod("getEditor").invoke(fragment);
                Object content = editor.getClass().getMethod("getText").invoke(editor);
                content.getClass().getMethod("insert", int.class, int.class, CharSequence.class)
                        .invoke(content, 0, 0, "dialog-unsaved-marker");
            } catch (Exception e) {
                throw new AssertionError("Editor insert failed", e);
            }
        });
        instrumentation.runOnMainSync(activity::onBackPressed);
        View dialog = pollDialog(activity, context.getString(R.string.paged_editor_unsaved_title),
                30_000);
        assertNotNull("Unsaved-changes dialog shown", dialog);
        assertEquals(context.getString(R.string.save),
                buttonText(dialog, android.R.id.button1));
        assertEquals(context.getString(R.string.paged_editor_discard),
                buttonText(dialog, android.R.id.button3));
        assertEquals(context.getString(android.R.string.cancel),
                buttonText(dialog, android.R.id.button2));

        clickButton(dialog, android.R.id.button2);
        instrumentation.waitForIdleSync();
        assertNull("Dialog dismissed by Cancel",
                pollDialog(activity, context.getString(R.string.paged_editor_unsaved_title), 0));
        assertTrue("Activity survives Cancel",
                !activity.isFinishing() && !activity.isDestroyed());

        instrumentation.runOnMainSync(activity::onBackPressed);
        dialog = pollDialog(activity, context.getString(R.string.paged_editor_unsaved_title),
                30_000);
        assertNotNull("Unsaved dialog re-shown", dialog);
        clickButton(dialog, android.R.id.button3);
        assertTrue("Discard finishes the activity", pollDestroyed(activity, 10_000));
    }

    private PagedTextEditorActivity launch(File file) {
        PagedTextEditorActivity activity = (PagedTextEditorActivity) instrumentation
                .startActivitySync(new Intent(context, PagedTextEditorActivity.class)
                        .putExtra("path", file.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        launched.add(activity);
        return activity;
    }

    private void pollPagedReady(PagedTextEditorActivity activity, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Object> paged = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> paged.set(getField(activity, "paged")));
            if (paged.get() != null) return;
            Thread.sleep(200);
        }
        fail("Paged file never became ready");
    }

    private boolean pollDestroyed(PagedTextEditorActivity activity, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (activity.isDestroyed()) return true;
            Thread.sleep(200);
        }
        return activity.isDestroyed();
    }

    private View pollDialog(Activity activity, String title, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null
                        && findText(root, title) != null) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private String buttonText(View dialog, int buttonId) {
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            text.set(button instanceof TextView textView ? textView.getText().toString() : null);
        });
        return text.get();
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static Object getField(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (Exception e) {
            throw new AssertionError("Cannot read field " + name, e);
        }
    }

    private void setBooleanField(Object target, String name, boolean value) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            instrumentation.runOnMainSync(() -> {
                try {
                    field.setBoolean(target, value);
                } catch (IllegalAccessException e) {
                    throw newAssertionError(e);
                }
            });
        } catch (NoSuchFieldException e) {
            throw new AssertionError("Cannot find field " + name, e);
        }
    }

    private static AssertionError newAssertionError(Throwable cause) {
        AssertionError error = new AssertionError("Reflection write failed");
        error.initCause(cause);
        return error;
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }
}
