package io.github.abdu.ui.files;

import io.github.abdu.ui.main.BookmarksLazyInitOps;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.files.BookmarksController;
import io.github.abdu.ui.files.NavigationHistoryEntry;
import io.github.abdu.ui.files.PaneNavigationController;

/** Checks the history item long-press menu and the history batch delete flow. */
public class HistoryMenuInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity host;
    private BookmarksController bookmarksUI;
    private int initialHistoryCount;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            PaneNavigationController nav = host.getNavigation();
            nav.push(true, new NavigationHistoryEntry(
                    new File("/storage/emulated/0/Documents"), false, null));
            nav.push(true, new NavigationHistoryEntry(
                    new File("/storage/emulated/0/Download"), false, null));
            initialHistoryCount = nav.historyFor(true).size();
        });
        instrumentation.runOnMainSync(() -> BookmarksLazyInitOps.openBookmarksDrawer(host));
        instrumentation.waitForIdleSync();
        bookmarksUI = readField(host, "bookmarksUI", BookmarksController.class);
        pollUntil(() -> {
            ListView list = readField(host, "historyList", ListView.class);
            return list != null && list.getAdapter() != null && list.getAdapter().getCount() >= 2;
        }, "History list ready");
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    @Test public void historyLongPressMenuAndBatchDelete() throws Exception {
        ListView history = readField(host, "historyList", ListView.class);
        assertNotNull("History list present", history);
        instrumentation.runOnMainSync(() -> bookmarksUI.showHistoryItemMenu(0, history));
        View popup = pollPopupText(host.getString(R.string.delete), 30_000);
        assertNotNull("History item menu shown", popup);
        List<String> texts = popupTexts(popup);
        assertTrue("Delete row present: " + texts, texts.contains(host.getString(R.string.delete)));
        assertTrue("Batch delete row present: " + texts,
                texts.contains(host.getString(R.string.history_batch_delete)));
        assertTrue("Add bookmark row present: " + texts,
                texts.contains(host.getString(R.string.menu_add_bookmark)));
        assertTrue("Create shortcut row present: " + texts,
                texts.contains(host.getString(R.string.plugin_create_shortcut)));

        clickPopupItem(popup, host.getString(R.string.history_batch_delete));
        pollUntil(() -> bookmarksUI.isHistoryBatchMode(), "History batch mode active");
        instrumentation.runOnMainSync(() -> {
            View bar = host.findViewById(R.id.bookmarksBatchBar);
            assertNotNull("Batch bar present", bar);
            assertTrue("Batch bar shown", bar.getVisibility() == View.VISIBLE);
            assertTrue("Copy hidden in history batch mode",
                    host.findViewById(R.id.batchCopy).getVisibility() == View.GONE);
            assertTrue("Move hidden in history batch mode",
                    host.findViewById(R.id.batchMove).getVisibility() == View.GONE);
        });

        instrumentation.runOnMainSync(() -> bookmarksUI.handleHistoryItemClick(0));
        instrumentation.runOnMainSync(() -> host.findViewById(R.id.batchDelete).performClick());
        View confirm = pollByTitle(host.getString(R.string.delete), 30_000);
        assertNotNull("Batch delete confirmation shown", confirm);
        instrumentation.runOnMainSync(() -> {
            View button = confirm.findViewById(android.R.id.button1);
            assertNotNull("Confirm button present", button);
            assertTrue(button.performClick());
        });
        pollUntil(() -> host.getNavigation().historyFor(true).size() == initialHistoryCount - 1,
                "Selected history entry removed");
        instrumentation.runOnMainSync(() -> {
            assertFalse("Batch mode ended", bookmarksUI.isHistoryBatchMode());
            assertTrue("Batch bar hidden",
                    host.findViewById(R.id.bookmarksBatchBar).getVisibility() == View.GONE);
        });

        instrumentation.runOnMainSync(() -> bookmarksUI.showHistoryItemMenu(0, history));
        View secondPopup = pollPopupText(host.getString(R.string.delete), 30_000);
        assertNotNull("History item menu shown again", secondPopup);
        clickPopupItem(secondPopup, host.getString(R.string.delete));
        pollUntil(() -> host.getNavigation().historyFor(true).size() == initialHistoryCount - 2,
                "Single history entry removed");
    }

    private <T> T readField(Object target, String name, Class<T> type) {
        try {
            Field field = MainActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return type.cast(field.get(target));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private List<String> popupTexts(View popup) {
        List<String> texts = new ArrayList<>();
        for (TextView text : all(popup, TextView.class)) {
            if (text.getText() != null) texts.add(text.getText().toString());
        }
        return texts;
    }

    private View pollPopupText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (!root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                for (TextView candidate : all(root, TextView.class)) {
                    if (candidate.getText() != null
                            && text.contentEquals(candidate.getText())) return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (!root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void clickPopupItem(View popup, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = all(popup, ListView.class).get(0);
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                for (TextView candidate : all(row, TextView.class)) {
                    if (candidate.getText() != null
                            && text.contentEquals(candidate.getText())) {
                        assertTrue(list.performItemClick(row, i,
                                list.getAdapter().getItemId(i)));
                        return;
                    }
                }
            }
            throw new AssertionError("Popup item not found: " + text
                    + "; texts=" + popupTexts(popup));
        });
        instrumentation.waitForIdleSync();
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }
}
