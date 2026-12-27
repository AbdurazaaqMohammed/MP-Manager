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

import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;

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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.text.PagedPageCache;
import io.github.abdurazaaqmohammed.domain.editor.text.PagedTextFile;

/**
 * Paged editor page-turn cache (P1.4a): opening a page fills the cache with
 * its neighbours, and switching to a prefetched page applies exactly the
 * cached page text. Runs against the isolated {@code .editorregression}
 * package so the installed app is never touched.
 */
public class PagedPageCacheInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<PagedTextEditorActivity> launched = new ArrayList<>();
    private File sourceFile;
    private File sessionDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        sourceFile = new File(context.getCacheDir(), "paged-cache-pages.txt");
        // Comfortably more than three 256 KB pages; line aligned by the pager.
        StringBuilder body = new StringBuilder();
        for (int block = 0; block < 8; block++) {
            for (int line = 0; line < 160; line++) {
                body.append("B").append(block).append("-L").append(line).append('-');
                for (int pad = 0; pad < 60; pad++) body.append("abcdefghij");
                body.append('\n');
            }
        }
        Files.write(sourceFile.toPath(), body.toString().getBytes(StandardCharsets.UTF_8));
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

    @Test public void neighbourPrefetchFillsCacheAndPageTurnShowsCachedPage()
            throws Exception {
        PagedTextEditorActivity activity = launch();
        pollPagedReady(activity, 30_000);
        sessionDir = (File) getField(activity, "sessionDir");
        assertNotNull("Session dir present", sessionDir);
        int pageCount = intField(activity, "paged", "pageCount");
        assertTrue("Source must split into at least 3 pages, got " + pageCount,
                pageCount >= 3);

        // Page 0 settles, then its prefetch fills page 1 (and no other).
        waitForPage(activity, 0, 30_000);
        PagedPageCache cache = cacheOf(activity);
        pollUntil(() -> cache.contains(1), 20_000,
                "Neighbour page 1 was not prefetched");

        String expectedPage1 = readPage(1);
        assertTrue("Page 1 must contain data", expectedPage1.length() > 0);

        // The cached turn must land the exact page text, not a stale page.
        instrumentation.runOnMainSync(() -> invokeSwitch(activity, 1));
        waitForPage(activity, 1, 30_000);
        assertEquals("Cached page turn shows page 1",
                expectedPage1, editorText(activity));

        // And the new page's own neighbour is prefetched in turn.
        pollUntil(() -> cache.contains(2), 20_000,
                "Neighbour page 2 was not prefetched after the turn");
        assertTrue("Cache must stay bounded to 3 pages", cache.size() <= 3);
    }

    @Test public void saveWithQueuedPrefetchThenPageTurnsAndRecreateKeepsExactBytes()
            throws Exception {
        byte[] original = Files.readAllBytes(sourceFile.toPath());
        PagedTextEditorActivity activity = launch();
        pollPagedReady(activity, 30_000);
        waitForPage(activity, 0, 30_000);
        sessionDir = (File) mainGet(activity, "sessionDir");
        PagedPageCache cache = cacheOf(activity);
        pollUntil(() -> cache.contains(0) && cache.contains(1), 20_000,
                "Initial page and neighbour were not cached");

        String prefix = "saved page zero \u20ac\n";
        instrumentation.runOnMainSync(() -> insertPrefix(activity, prefix));
        assertTrue("Actual editor edit marks page dirty", isDirtyOnMain(activity));
        String savedPage = editorText(activity);
        // Queue a neighbour prefetch of page 0 and Save behind the IO lock.
        // Either acquisition order must leave the session and cache at the
        // saved text once both workers have completed.
        Object ioLock = mainGet(activity, "pageIoLock");
        synchronized (ioLock) {
            cache.remove(0);
            instrumentation.runOnMainSync(() -> {
                invokePrefetch(activity, 1);
                MaterialToolbar toolbar = activity.findViewById(R.id.pagedToolbar);
                assertTrue("Save dispatched through activity menu", activity.onOptionsItemSelected(
                        toolbar.getMenu().findItem(R.id.action_save)));
            });
            assertTrue("Save is pending behind delayed IO", mainBoolean(activity, "saving"));
            assertTrue("Prefetch cannot fill the page while IO is delayed", !cache.contains(0));
        }
        pollUntil(() -> !mainBoolean(activity, "saving") && !mainBoolean(activity, "busy")
                        && !isDirtyOnMain(activity),
                30_000, "Save did not complete");
        pollUntil(() -> cache.contains(2), 20_000, "Queued neighbour prefetch did not complete");

        byte[] expected = (prefix + new String(original, StandardCharsets.UTF_8))
                .getBytes(StandardCharsets.UTF_8);
        assertArrayEquals("Save writes exactly the edited source", expected,
                Files.readAllBytes(sourceFile.toPath()));
        assertEquals("Save replaces old cached page text", savedPage, cache.get(0));
        assertEquals("Session holds saved page", savedPage, readPage(0));

        instrumentation.runOnMainSync(() -> assertTrue(
                activity.findViewById(R.id.paged_next).performClick()));
        waitForPage(activity, 1, 30_000);
        instrumentation.runOnMainSync(() -> assertTrue(
                activity.findViewById(R.id.paged_prev).performClick()));
        waitForPage(activity, 0, 30_000);

        assertEquals("Cached revisit retains saved edits", savedPage, editorText(activity));
        assertArrayEquals("Revisit leaves saved bytes intact", expected,
                Files.readAllBytes(sourceFile.toPath()));

        PagedTextEditorActivity restored = recreate(activity);
        pollPagedReady(restored, 30_000);
        waitForPage(restored, 0, 30_000);
        assertEquals("Recreation reuses the saved session", sessionDir,
                mainGet(restored, "sessionDir"));
        assertEquals("Recreated editor retains saved text", savedPage, editorText(restored));
        assertTrue("Saved page stays clean after recreation", !isDirtyOnMain(restored));
        assertEquals("Recreated session retains saved text", savedPage, readPage(0));
        assertEquals("Recreated cache starts with saved text", savedPage, cacheOf(restored).get(0));
        assertArrayEquals("Recreation leaves saved source bytes intact", expected,
                Files.readAllBytes(sourceFile.toPath()));
    }

    private PagedTextEditorActivity recreate(PagedTextEditorActivity activity) {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                PagedTextEditorActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(activity::recreate);
            PagedTextEditorActivity restored = (PagedTextEditorActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 20_000);
            assertNotNull("Host recreated", restored);
            launched.add(restored);
            return restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private static void invokePrefetch(PagedTextEditorActivity activity, int page) {
        try {
            Method method = PagedTextEditorActivity.class
                    .getDeclaredMethod("prefetchNeighbours", int.class);
            method.setAccessible(true);
            method.invoke(activity, page);
        } catch (Exception e) {
            throw new AssertionError("prefetchNeighbours failed", e);
        }
    }

    private static void insertPrefix(PagedTextEditorActivity activity, String prefix) {
        try {
            Object fragment = getField(activity, "editorFragment");
            Object editor = fragment.getClass().getMethod("getEditor").invoke(fragment);
            Object content = editor.getClass().getMethod("getText").invoke(editor);
            content.getClass().getMethod("insert", int.class, int.class, CharSequence.class)
                    .invoke(content, 0, 0, prefix);
        } catch (Exception e) {
            throw new AssertionError("Editor insert failed", e);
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

    private String readPage(int page) throws Exception {
        File pageFile = new File(new File(sessionDir, "pages"), "p" + page);
        return new String(Files.readAllBytes(pageFile.toPath()), StandardCharsets.UTF_8);
    }

    private PagedPageCache cacheOf(PagedTextEditorActivity activity) {
        AtomicReference<PagedPageCache> cache = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> cache.set(
                (PagedPageCache) getField(activity, "pageCache")));
        return cache.get();
    }

    private void invokeSwitch(PagedTextEditorActivity activity, int page) {
        try {
            Method method = PagedTextEditorActivity.class
                    .getDeclaredMethod("switchToPage", int.class);
            method.setAccessible(true);
            method.invoke(activity, page);
        } catch (Exception e) {
            throw new AssertionError("switchToPage failed", e);
        }
    }

    private void waitForPage(PagedTextEditorActivity activity, int page, long timeoutMs)
            throws Exception {
        pollUntil(() -> mainInt(activity, "currentPage") == page
                        && !mainBoolean(activity, "busy"),
                timeoutMs, "Editor never settled on page " + page);
    }

    private String editorText(PagedTextEditorActivity activity) {
        AtomicReference<String> text = new AtomicReference<>("");
        instrumentation.runOnMainSync(() -> {
            Object fragment = getField(activity, "editorFragment");
            if (fragment != null) text.set(editorTextOf(fragment));
        });
        return text.get();
    }

    private interface Condition {
        boolean holds() throws Exception;
    }

    private void pollUntil(Condition condition, long timeoutMs, String message)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.holds()) return;
            Thread.sleep(100);
        }
        fail(message);
    }

    private void pollPagedReady(PagedTextEditorActivity activity, long timeoutMs)
            throws Exception {
        pollUntil(() -> mainGet(activity, "paged") != null, timeoutMs,
                "Paged file never became ready");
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

    private static int intField(Object target, String name) {
        return ((Number) getField(target, name)).intValue();
    }

    private static int intField(Object target, String field, String method) {
        try {
            Object value = getField(target, field);
            Method m = value.getClass().getMethod(method);
            return ((Number) m.invoke(value)).intValue();
        } catch (Exception e) {
            throw new AssertionError("Cannot read " + field + "." + method, e);
        }
    }

    private Object mainGet(Object target, String name) {
        AtomicReference<Object> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> value.set(getField(target, name)));
        return value.get();
    }

    private int mainInt(Object target, String name) {
        return ((Number) mainGet(target, name)).intValue();
    }

    private boolean mainBoolean(Object target, String name) {
        return (Boolean) mainGet(target, name);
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
