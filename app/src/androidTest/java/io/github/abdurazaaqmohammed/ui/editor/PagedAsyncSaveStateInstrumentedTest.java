package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.text.PagedTextEditorActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.domain.editor.text.PagedTextFile;

/**
 * Async dirty-page commit from {@code onSaveInstanceState} (§8.78 deferral,
 * §8.123): the write lands off the main thread, and a recreate restores the
 * edited text (the restoring instance awaits the pending write latch).
 */
public class PagedAsyncSaveStateInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<PagedTextEditorActivity> launched = new ArrayList<>();
    private File sourceFile;
    private File sessionDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        sourceFile = new File(context.getCacheDir(), "paged-async-savestate.txt");
        Files.write(sourceFile.toPath(), "one\ntwo\n".getBytes(StandardCharsets.UTF_8));
    }

    @After public void tearDown() {
        for (PagedTextEditorActivity activity : launched) {
            if (!activity.isDestroyed()) {
                instrumentation.runOnMainSync(activity::finish);
            }
        }
        instrumentation.waitForIdleSync();
        if (sourceFile != null && sourceFile.exists()) sourceFile.delete();
        if (sessionDir != null) PagedTextFile.deleteRecursively(sessionDir);
    }

    @Test public void dirtyWriteFromSaveStateLandsAsyncAndSurvivesRecreate()
            throws Exception {
        PagedTextEditorActivity activity = launch();
        pollPagedReady(activity, 30_000);
        sessionDir = (File) getField(activity, "sessionDir");
        assertNotNull("Session dir present", sessionDir);

        // Edit the loaded page and mark dirty the way the editor callback does.
        // Sora types are reached reflectively (not on the test classpath).
        final PagedTextEditorActivity first = activity;
        instrumentation.runOnMainSync(() -> editPage(first, "edited line\n"));
        instrumentation.runOnMainSync(() -> first.onContentModified(null));
        instrumentation.waitForIdleSync();
        assertEquals("Dirty after edit", true, isDirtyOnMain(activity));

        // Save-state must not block on disk IO, but the write lands async.
        instrumentation.runOnMainSync(() -> invokeSaveInstanceState(first, new Bundle()));
        File page0 = new File(new File(sessionDir, "pages"), "p0");
        long deadline = SystemClock.uptimeMillis() + 15_000;
        String landed = "";
        while (SystemClock.uptimeMillis() < deadline) {
            if (page0.isFile()) {
                landed = new String(Files.readAllBytes(page0.toPath()),
                        StandardCharsets.UTF_8);
                if ("edited line\n".equals(landed)) break;
            }
            Thread.sleep(200);
        }
        assertEquals("Async dirty write landed in page file", "edited line\n", landed);

        // Recreate: the new instance must reopen with the edited text.
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                PagedTextEditorActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(activity::recreate);
            Activity restored = instrumentation.waitForMonitorWithTimeout(monitor, 20_000);
            assertNotNull("Host recreated", restored);
            activity = (PagedTextEditorActivity) restored;
            launched.add(activity);
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        pollPagedReady(activity, 30_000);

        deadline = SystemClock.uptimeMillis() + 15_000;
        String editorText = "";
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<String> text = new AtomicReference<>("");
            PagedTextEditorActivity current = activity;
            instrumentation.runOnMainSync(() -> {
                Object fragment = getField(current, "editorFragment");
                if (fragment != null) text.set(editorTextOf(fragment));
            });
            editorText = text.get();
            if (editorText.contains("edited line")) break;
            Thread.sleep(200);
        }
        assertTrue("Restored editor shows edited text, got: " + editorText,
                editorText.contains("edited line"));
    }

    private static void editPage(Object activity, String newText) {
        Object fragment = getField(activity, "editorFragment");
        try {
            Object editor = fragment.getClass().getMethod("getEditor").invoke(fragment);
            try {
                editor.getClass().getMethod("setText", CharSequence.class)
                        .invoke(editor, newText);
                return;
            } catch (NoSuchMethodException ignored) {
                // Fall through to the Content-based fragment API.
            }
            Class<?> contentClass = Class.forName("io.rosemoe.sora.text.Content");
            Object content = contentClass.getConstructor(String.class)
                    .newInstance(newText);
            fragment.getClass().getMethod("setText", contentClass)
                    .invoke(fragment, content);
        } catch (Exception e) {
            throw new AssertionError("reflective edit failed", e);
        }
    }

    private static String editorTextOf(Object fragment) {
        try {
            Object editor = fragment.getClass().getMethod("getEditor").invoke(fragment);
            if (editor == null) return "";
            Object text = editor.getClass().getMethod("getText").invoke(editor);
            return text == null ? "" : text.toString();
        } catch (Exception e) {
            throw new AssertionError("reflective editor text failed", e);
        }
    }

    // onSaveInstanceState is protected in PagedTextEditorActivity; invoke it
    // reflectively to trigger the async dirty-page commit from this package.
    private static void invokeSaveInstanceState(PagedTextEditorActivity activity, Bundle outState) {
        try {
            Method method = activity.getClass()
                    .getDeclaredMethod("onSaveInstanceState", Bundle.class);
            method.setAccessible(true);
            method.invoke(activity, outState);
        } catch (Exception e) {
            throw new AssertionError("reflective save-state failed", e);
        }
    }

    private PagedTextEditorActivity launch() {
        PagedTextEditorActivity activity = (PagedTextEditorActivity) instrumentation
                .startActivitySync(new Intent(context, PagedTextEditorActivity.class)
                        .putExtra("path", sourceFile.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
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

    private boolean booleanField(Object target, String name) {
        AtomicReference<Boolean> value = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = target.getClass().getDeclaredField(name);
                field.setAccessible(true);
                value.set(field.getBoolean(target));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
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

    private boolean isDirtyOnMain(Object target) {
        final java.util.concurrent.atomic.AtomicBoolean v = new java.util.concurrent.atomic.AtomicBoolean();
        instrumentation.runOnMainSync(() -> v.set(((PagedTextEditorActivity) target).isPageDirty()));
        return v.get();
    }
}
