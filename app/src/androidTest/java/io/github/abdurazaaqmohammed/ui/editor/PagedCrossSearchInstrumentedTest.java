package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.content.Intent;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.util.io.PagedSearch;
import io.github.abdurazaaqmohammed.util.io.PagedTextFile;

/**
 * Cross-page search wiring (P1.4b): a result chosen from the file-wide scan
 * switches the paged editor to that page and places the editor caret on the
 * matched line/column.
 */
public class PagedCrossSearchInstrumentedTest {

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
        sourceFile = new File(context.getCacheDir(), "paged-cross-search.txt");
        StringBuilder body = new StringBuilder();
        for (int block = 0; block < 8; block++) {
            for (int line = 0; line < 160; line++) {
                body.append("B").append(block).append("-L").append(line).append(' ');
                if (line % 20 == 0) body.append("NEEDLE ");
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

    @Test public void chosenResultLoadsItsPageAndSelectsTheMatch() throws Exception {
        PagedTextEditorActivity activity = launch();
        pollReady(activity, 30_000);
        sessionDir = (File) getField(activity, "sessionDir");
        waitFor(activity, () -> mainInt(activity, "currentPage") == 0
                && !mainBoolean(activity, "busy"), 30_000, "page 0 never settled");

        PagedTextFile paged = (PagedTextFile) getField(activity, "paged");
        assertNotNull(paged);
        assertTrue("fixture must span several pages", paged.pageCount() > 1);
        final PagedSearch.Match target = firstMatchAfterFirstPage(paged);
        assertNotNull("fixture needs a match outside page 0", target);

        instrumentation.runOnMainSync(() -> invokeOpenMatch(activity, target));
        waitFor(activity, () -> mainInt(activity, "currentPage") == target.page
                        && !mainBoolean(activity, "busy"),
                30_000, "search result page never loaded");

        AtomicReference<String> line = new AtomicReference<>("");
        instrumentation.runOnMainSync(() -> {
            Object fragment = getField(activity, "editorFragment");
            String[] lines = editorTextOf(fragment).split("\n", -1);
            if (target.startLine < lines.length) line.set(lines[target.startLine]);
        });
        assertEquals("editor shows the matched page line",
                "NEEDLE", line.get().substring(
                        target.startColumn, target.endColumn));

        AtomicInteger caretLine = new AtomicInteger(-1);
        AtomicInteger caretColumn = new AtomicInteger(-1);
        instrumentation.runOnMainSync(() -> {
            try {
                Object fragment = getField(activity, "editorFragment");
                Object editor = fragment.getClass().getMethod("getEditor").invoke(fragment);
                Object cursor = editor.getClass().getMethod("getCursor").invoke(editor);
                caretLine.set((Integer) cursor.getClass()
                        .getMethod("getLeftLine").invoke(cursor));
                caretColumn.set((Integer) cursor.getClass()
                        .getMethod("getLeftColumn").invoke(cursor));
            } catch (Exception e) {
                throw new AssertionError("cursor reflection failed", e);
            }
        });
        assertEquals("caret line matches result", target.startLine, caretLine.get());
        assertEquals("caret column matches result", target.startColumn, caretColumn.get());
    }

    private static PagedSearch.Match firstMatchAfterFirstPage(PagedTextFile paged)
            throws Exception {
        List<PagedSearch.Match> matches = PagedSearch.findAll(paged, "NEEDLE", false, 100);
        for (PagedSearch.Match match : matches) {
            if (match.page > 0) return match;
        }
        return null;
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

    private static void invokeOpenMatch(Object activity, PagedSearch.Match match) {
        try {
            Method method = PagedTextEditorActivity.class
                    .getDeclaredMethod("openSearchMatch", PagedSearch.Match.class);
            method.setAccessible(true);
            method.invoke(activity, match);
        } catch (Exception e) {
            throw new AssertionError("openSearchMatch failed", e);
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

    private void pollReady(PagedTextEditorActivity activity, long timeoutMs) throws Exception {
        waitFor(activity, () -> mainGet(activity, "paged") != null, timeoutMs,
                "Paged file never became ready");
    }

    private interface Condition {
        boolean holds() throws Exception;
    }

    private void waitFor(Object target, Condition condition, long timeoutMs, String message)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.holds()) return;
            Thread.sleep(100);
        }
        fail(message);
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
}
