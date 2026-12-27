package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.text.PagedTextEditorActivity;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.text.PagedSearch;
import io.github.abdurazaaqmohammed.domain.editor.text.PagedTextFile;

/**
 * Exercises Search all pages through its real menu, input and result list.
 * Scans must preserve the dirty buffer and exact session/source bytes until
 * a result on another page is chosen; Reload/Discard keeps its prior baseline.
 */
@SdkSuppress(minSdkVersion = 29)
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
        StringBuilder body = new StringBuilder("\uFEFF");
        for (int block = 0; block < 8; block++) {
            for (int line = 0; line < 160; line++) {
                body.append("B").append(block).append("-L").append(line).append(' ');
                if (line % 20 == 0) body.append("NEEDLE ");
                for (int pad = 0; pad < 60; pad++) body.append("abcdefghij");
                body.append("\r\n");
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
        PagedTextEditorActivity activity = launchReady();
        SessionBytes baseline = snapshotSession(activity);
        insertPrefix(activity, "pending navigation edit \u20ac\n");
        String editedPage = editorText(activity);

        PagedTextFile paged = (PagedTextFile) mainGet(activity, "paged");
        assertNotNull(paged);
        assertTrue("fixture must span several pages", paged.pageCount() > 1);
        final PagedSearch.Match target = firstMatchAfterFirstPage(paged);
        assertNotNull("fixture needs a match outside page 0", target);

        View results = search(activity, "NEEDLE", true);
        assertNotNull("Actual scan shows result list", results);
        assertTrue("Scanning keeps dirty buffer", isDirtyOnMain(activity));
        assertSessionBytesUnchanged(baseline);
        String targetLabel = context.getString(R.string.paged_editor_search_result,
                target.page + 1, target.startLine + 1, target.snippet);
        instrumentation.runOnMainSync(() -> {
            ListView list = find(results, ListView.class);
            assertNotNull("Result list present", list);
            int index = -1;
            for (int i = 0; i < list.getAdapter().getCount(); i++) {
                if (targetLabel.contentEquals(list.getAdapter().getItem(i).toString())) {
                    index = i;
                    break;
                }
            }
            assertTrue("Result from another page is listed", index >= 0);
            assertTrue("Select actual result row", list.performItemClick(
                    list.getAdapter().getView(index, null, list), index,
                    list.getAdapter().getItemId(index)));
        });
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
        assertEquals("Selecting another page commits the edited page to the session",
                editedPage, paged.readPage(0));
        assertArrayEquals("Result navigation does not save source", baseline.source,
                Files.readAllBytes(sourceFile.toPath()));
        assertFalse("Target page starts clean like a normal page turn",
                isDirtyOnMain(activity));
        instrumentation.runOnMainSync(() -> assertTrue(
                activity.findViewById(R.id.paged_prev).performClick()));
        waitFor(activity, () -> mainInt(activity, "currentPage") == 0
                        && !mainBoolean(activity, "busy"), 30_000, "return to page 0 failed");
        assertEquals("Revisit uses the committed edited page", editedPage, editorText(activity));
    }

    @Test public void dirtySearchWithNoMatchesThenReloadDiscardsOnlyBufferEdits()
            throws Exception {
        PagedTextEditorActivity activity = launchReady();
        SessionBytes baseline = snapshotSession(activity);
        String originalEditorText = editorText(activity);
        insertPrefix(activity, "UNSAVED_SNAPSHOT \u20ac\n");
        String edited = editorText(activity);

        search(activity, "MISSING_QUERY_WITHOUT_MATCH", false);

        assertTrue("No-match scan preserves dirty state", isDirtyOnMain(activity));
        assertEquals("No-match scan preserves editor text", edited, editorText(activity));
        assertSessionBytesUnchanged(baseline);
        reloadAndDiscard(activity);
        assertEquals("Reload discards uncommitted edit", originalEditorText, editorText(activity));
        assertSessionBytesUnchanged(baseline);
    }

    @Test public void dirtySnapshotSearchCancelThenReloadKeepsExactBomAndCrlfBytes()
            throws Exception {
        PagedTextEditorActivity activity = launchReady();
        SessionBytes baseline = snapshotSession(activity);
        String originalEditorText = editorText(activity);
        insertPrefix(activity, "UNSAVED_SNAPSHOT \u20ac\n");
        String edited = editorText(activity);

        View results = search(activity, "UNSAVED_SNAPSHOT", true);
        assertNotNull("Unsaved snapshot is searchable", results);
        instrumentation.runOnMainSync(() -> {
            ListView list = find(results, ListView.class);
            assertNotNull(list);
            assertEquals("Snapshot-only query has one match", 1, list.getAdapter().getCount());
            assertTrue(list.getAdapter().getItem(0).toString().contains("UNSAVED_SNAPSHOT"));
        });
        clickButton(results, android.R.id.button2);

        assertTrue("Cancelling results preserves dirty state", isDirtyOnMain(activity));
        assertEquals("Cancelling results preserves editor text", edited, editorText(activity));
        assertSessionBytesUnchanged(baseline);
        reloadAndDiscard(activity);
        assertEquals("Discard restores the original session page",
                originalEditorText, editorText(activity));
        assertSessionBytesUnchanged(baseline);
    }

    @Test public void selectingCurrentPageSnapshotResultKeepsDirtyBufferAndReloadBaseline()
            throws Exception {
        PagedTextEditorActivity activity = launchReady();
        SessionBytes baseline = snapshotSession(activity);
        String originalEditorText = editorText(activity);
        insertPrefix(activity, "UNSAVED_SNAPSHOT \u20ac\n");
        String edited = editorText(activity);

        View results = search(activity, "UNSAVED_SNAPSHOT", true);
        instrumentation.runOnMainSync(() -> {
            ListView list = find(results, ListView.class);
            assertNotNull("Snapshot result list present", list);
            assertEquals("Only the unsaved page matches", 1, list.getAdapter().getCount());
            assertTrue("Select current-page result", list.performItemClick(
                    list.getAdapter().getView(0, null, list), 0,
                    list.getAdapter().getItemId(0)));
        });
        instrumentation.waitForIdleSync();

        assertEquals("Current-page result does not navigate", 0, mainInt(activity, "currentPage"));
        assertTrue("Current-page selection preserves dirty state", isDirtyOnMain(activity));
        assertEquals("Current-page selection preserves text", edited, editorText(activity));
        assertSessionBytesUnchanged(baseline);
        reloadAndDiscard(activity);
        assertEquals("Reload still discards the searched edit", originalEditorText,
                editorText(activity));
        assertSessionBytesUnchanged(baseline);
    }

    private PagedTextEditorActivity launchReady() throws Exception {
        PagedTextEditorActivity activity = launch();
        pollReady(activity, 30_000);
        waitFor(activity, () -> mainInt(activity, "currentPage") == 0
                && !mainBoolean(activity, "busy"), 30_000, "page 0 never settled");
        sessionDir = (File) mainGet(activity, "sessionDir");
        return activity;
    }

    private View search(PagedTextEditorActivity activity, String query, boolean expectResults)
            throws Exception {
        selectMenu(activity, R.id.action_search_all);
        View inputDialog = pollDialog(activity,
                context.getString(R.string.paged_editor_search_all), 10_000);
        assertNotNull("Search input dialog shown", inputDialog);
        instrumentation.runOnMainSync(() -> {
            TextInputEditText input = find(inputDialog, TextInputEditText.class);
            assertNotNull("Search text input present", input);
            input.setText(query);
        });
        clickButton(inputDialog, android.R.id.button1);
        waitFor(activity, () -> !mainBoolean(activity, "busy"),
                30_000, "actual search scan never completed");
        if (expectResults) return pollResultDialog(activity, 10_000);
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) == activity && root.isAttachedToWindow() && root.isShown()) {
                    assertTrue("No-match search shows neither results nor an error dialog",
                            root.findViewById(androidx.appcompat.R.id.alertTitle) == null);
                }
            }
        });
        return null;
    }

    private void reloadAndDiscard(PagedTextEditorActivity activity) throws Exception {
        selectMenu(activity, R.id.action_reload);
        View dialog = pollDialog(activity,
                context.getString(R.string.paged_editor_unsaved_title), 10_000);
        assertNotNull("Dirty page still prompts before Reload", dialog);
        instrumentation.runOnMainSync(() -> assertNotNull("Reload explains buffer discard",
                findText(dialog, context.getString(R.string.paged_editor_reload_discard_message))));
        clickButton(dialog, android.R.id.button1);
        waitFor(activity, () -> !mainBoolean(activity, "busy")
                        && !isDirtyOnMain(activity),
                30_000, "Reload did not discard dirty buffer");
    }

    private void selectMenu(PagedTextEditorActivity activity, int itemId) {
        instrumentation.runOnMainSync(() -> {
            MaterialToolbar toolbar = activity.findViewById(R.id.pagedToolbar);
            assertNotNull("Toolbar menu item exists", toolbar.getMenu().findItem(itemId));
            assertTrue("Activity handles actual menu item", activity.onOptionsItemSelected(
                    toolbar.getMenu().findItem(itemId)));
        });
    }

    private void insertPrefix(PagedTextEditorActivity activity, String prefix) {
        instrumentation.runOnMainSync(() -> {
            try {
                Object fragment = getField(activity, "editorFragment");
                Object editor = fragment.getClass().getMethod("getEditor").invoke(fragment);
                Object content = editor.getClass().getMethod("getText").invoke(editor);
                content.getClass().getMethod("insert", int.class, int.class, CharSequence.class)
                        .invoke(content, 0, 0, prefix);
            } catch (Exception e) {
                throw new AssertionError("Editor insert failed", e);
            }
        });
        assertTrue("Actual editor edit marks page dirty", isDirtyOnMain(activity));
    }

    private String editorText(PagedTextEditorActivity activity) {
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> text.set(
                editorTextOf(getField(activity, "editorFragment"))));
        return text.get();
    }

    private SessionBytes snapshotSession(PagedTextEditorActivity activity) throws Exception {
        PagedTextFile paged = (PagedTextFile) mainGet(activity, "paged");
        SessionBytes snapshot = new SessionBytes();
        snapshot.source = Files.readAllBytes(sourceFile.toPath());
        snapshot.info = Files.readAllBytes(new File(sessionDir, "session.properties").toPath());
        for (int page = 0; page < paged.pageCount(); page++) {
            snapshot.pages.add(Files.readAllBytes(new File(sessionDir, "pages/p" + page).toPath()));
        }
        return snapshot;
    }

    private void assertSessionBytesUnchanged(SessionBytes baseline) throws Exception {
        assertArrayEquals("Source keeps exact BOM/CRLF bytes", baseline.source,
                Files.readAllBytes(sourceFile.toPath()));
        assertArrayEquals("Search/Reload never rewrites session metadata", baseline.info,
                Files.readAllBytes(new File(sessionDir, "session.properties").toPath()));
        for (int page = 0; page < baseline.pages.size(); page++) {
            assertArrayEquals("Session page " + page + " keeps exact bytes", baseline.pages.get(page),
                    Files.readAllBytes(new File(sessionDir, "pages/p" + page).toPath()));
        }
    }

    private static final class SessionBytes {
        byte[] source;
        byte[] info;
        final List<byte[]> pages = new ArrayList<>();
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

    private View pollDialog(Activity activity, String title, long timeoutMs) throws Exception {
        return pollDialog(activity, title, false, timeoutMs);
    }

    private View pollResultDialog(Activity activity, long timeoutMs) throws Exception {
        return pollDialog(activity, null, true, timeoutMs);
    }

    private View pollDialog(Activity activity, String title, boolean resultList, long timeoutMs)
            throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        waitFor(activity, () -> {
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (ownerActivity(root) != activity || !root.isAttachedToWindow()
                            || !root.isShown()
                            || root.findViewById(androidx.appcompat.R.id.alertTitle) == null) continue;
                    if (resultList ? find(root, ListView.class) != null
                            : findText(root, title) != null) {
                        found.set(root);
                        break;
                    }
                }
            });
            return found.get() != null;
        }, timeoutMs, "Dialog never appeared: " + (resultList ? "search results" : title));
        return found.get();
    }

    private void clickButton(View dialog, int id) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button clicked", button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity activity ? activity : null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView label && text.contentEquals(label.getText())) return label;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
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

    private boolean isDirtyOnMain(Object target) {
        final java.util.concurrent.atomic.AtomicBoolean v = new java.util.concurrent.atomic.AtomicBoolean();
        instrumentation.runOnMainSync(() -> v.set(((PagedTextEditorActivity) target).isPageDirty()));
        return v.get();
    }
}
