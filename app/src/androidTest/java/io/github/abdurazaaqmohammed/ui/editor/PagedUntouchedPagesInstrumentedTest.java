package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.text.PagedTextEditorActivity;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.text.PagedTextFile;

/**
 * Untouched paged-editor pages keep their bytes (§8.78 deferral, §8.121):
 * paging next/prev through an unedited CRLF file must not rewrite visited
 * pages through the editor round-trip (which would normalize CRLF to LF).
 */
public class PagedUntouchedPagesInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private PagedTextEditorActivity activity;
    private File sourceFile;
    private File sessionDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        sourceFile = new File(context.getCacheDir(), "paged-untouched-crlf.txt");
        StringBuilder content = new StringBuilder();
        for (int i = 0; i < 7000; i++) {
            content.append("line-").append(i).append('-');
            content.append("x".repeat(48));
            content.append("\r\n");
        }
        Files.write(sourceFile.toPath(),
                content.toString().getBytes(StandardCharsets.UTF_8));
    }

    @After public void tearDown() {
        if (activity != null && !activity.isDestroyed()) {
            instrumentation.runOnMainSync(activity::finish);
            instrumentation.waitForIdleSync();
        }
        activity = null;
        if (sourceFile != null && sourceFile.exists()) sourceFile.delete();
        if (sessionDir != null) PagedTextFile.deleteRecursively(sessionDir);
    }

    @Test public void pagingThroughUntouchedPagesPreservesBytes() throws Exception {
        activity = (PagedTextEditorActivity) instrumentation.startActivitySync(
                new Intent(context, PagedTextEditorActivity.class)
                        .putExtra("path", sourceFile.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        pollPagedReady(30_000);
        PagedTextFile paged = (PagedTextFile) getField(activity, "paged");
        assertTrue("Fixture spans multiple pages: " + paged.pageCount(),
                paged.pageCount() >= 2);
        sessionDir = (File) getField(activity, "sessionDir");
        assertNotNull("Session dir exposed for inspection", sessionDir);

        byte[] page0Before = Files.readAllBytes(new File(
                new File(sessionDir, "pages"), "p0").toPath());
        byte[] page1Before = Files.readAllBytes(new File(
                new File(sessionDir, "pages"), "p1").toPath());
        assertTrue("Baseline page 0 is CRLF",
                containsCrlf(page0Before));
        assertTrue("Baseline page 1 is CRLF",
                containsCrlf(page1Before));
        assertEquals("Starts on page 0 clean", 0, intField(activity, "currentPage"));
        assertEquals("Starts clean", false, isDirtyOnMain(activity));

        switchTo(1);
        assertArrayEquals("Page 0 untouched byte-for-byte after leaving it",
                page0Before, Files.readAllBytes(new File(
                        new File(sessionDir, "pages"), "p0").toPath()));

        switchTo(0);
        assertArrayEquals("Page 1 untouched byte-for-byte after leaving it",
                page1Before, Files.readAllBytes(new File(
                        new File(sessionDir, "pages"), "p1").toPath()));
        assertEquals("Still clean after round trip", false,
                isDirtyOnMain(activity));
    }

    private void switchTo(int targetPage) throws Exception {
        int buttonId = targetPage == 1 ? R.id.paged_next : R.id.paged_prev;
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (intField(activity, "currentPage") == targetPage) return;
            AtomicBoolean clicked = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> {
                View button = activity.findViewById(buttonId);
                clicked.set(button != null && button.isEnabled()
                        && button.performClick());
            });
            if (clicked.get()) {
                long settle = SystemClock.uptimeMillis() + 3_000;
                while (SystemClock.uptimeMillis() < settle) {
                    if (intField(activity, "currentPage") == targetPage) return;
                    Thread.sleep(200);
                }
            } else {
                Thread.sleep(300);
            }
        }
        fail("Never reached page " + targetPage
                + " (stuck at " + intField(activity, "currentPage") + ")");
    }

    private void pollPagedReady(long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Object> paged = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> paged.set(getField(activity, "paged")));
            if (paged.get() != null) return;
            Thread.sleep(200);
        }
        fail("Paged file never became ready");
    }

    private static boolean containsCrlf(byte[] bytes) {
        for (int i = 0; i + 1 < bytes.length; i++) {
            if (bytes[i] == '\r' && bytes[i + 1] == '\n') return true;
        }
        return false;
    }

    private int intField(Object target, String name) {
        AtomicReference<Integer> value = new AtomicReference<>(0);
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = target.getClass().getDeclaredField(name);
                field.setAccessible(true);
                value.set(field.getInt(target));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    private boolean booleanField(Object target, String name) {
        AtomicBoolean value = new AtomicBoolean();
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
