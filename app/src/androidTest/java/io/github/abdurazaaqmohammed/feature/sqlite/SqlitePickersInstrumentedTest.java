package io.github.abdurazaaqmohammed.feature.sqlite;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * SQLite delimiter + page-size pickers (§8.163, #162 pickers): shared
 * BaseDialog construction via DialogUtil.showHorizontal. Drives the real
 * viewer on a 120-row fixture: page-size picker (labels, selection
 * re-paginates 50→250, reflected in the page indicator), then tools →
 * Export CSV → delimiter picker selection (field updates, export launcher
 * reached; the system document picker is backed out of afterwards).
 */
@SdkSuppress(minSdkVersion = 29)
public class SqlitePickersInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SqliteViewerActivity host;
    private File fixture;
    private File fixtureDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixtureDir = new File(context.getCacheDir(), "sqlite-pickers-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "people.db");
        if (fixture.exists()) fixture.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(fixture, null);
        db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT)");
        db.beginTransaction();
        try {
            for (int i = 1; i <= 120; i++) {
                db.execSQL("INSERT INTO people (id, name) VALUES (" + i + ", 'person"
                        + i + "')");
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        db.close();

        Intent intent = new Intent(context, SqliteViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(SqliteViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteViewerActivity.EXTRA_ENCRYPTED, false);
        host = (SqliteViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (fixtureDir != null && fixtureDir.exists()) {
            File[] files = fixtureDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            fixtureDir.delete();
        }
    }

    @Test public void pageSizePickerRepaginatesAndDelimiterSelectionApplies()
            throws Exception {
        // 120 rows at default 100/page → 2 pages.
        pollPageInfo("1 / 2", 30_000);

        clickPageView();
        View picker = pollDialog(context.getString(R.string.sqlite_page_size_title), 30_000);
        assertNotNull("Page-size picker shown", picker);
        ListView list = find(picker, ListView.class);
        assertNotNull("Page-size list present", list);
        List<String> labels = new ArrayList<>();
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < list.getAdapter().getCount(); i++) {
                labels.add(String.valueOf(list.getAdapter().getItem(i)));
            }
        });
        assertEquals("Page-size labels",
                java.util.Arrays.asList("50 rows", "100 rows", "250 rows", "500 rows"),
                labels);

        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(0, null, list), 0,
                list.getAdapter().getItemId(0)));
        instrumentation.waitForIdleSync();
        assertTrue("Picker dismissed after selection",
                pollDialog(context.getString(R.string.sqlite_page_size_title), 5_000) == null);
        pollPageInfo("1 / 3", 15_000);

        // Tools → Export CSV → delimiter picker; Semicolon applies.
        View toolsButton = pollByContentDescription(
                context.getString(R.string.sqlite_tools), 15_000);
        assertNotNull("Tools button present", toolsButton);
        instrumentation.runOnMainSync(toolsButton::performClick);
        instrumentation.waitForIdleSync();
        View menu = pollDialog(context.getString(R.string.sqlite_tools), 30_000);
        assertNotNull("Tools menu shown", menu);
        ListView menuList = find(menu, ListView.class);
        assertNotNull("Tools list present", menuList);
        instrumentation.runOnMainSync(() -> menuList.performItemClick(
                menuList.getAdapter().getView(1, null, menuList), 1,
                menuList.getAdapter().getItemId(1)));
        instrumentation.waitForIdleSync();
        View delimiterDialog = pollDialog(
                context.getString(R.string.sqlite_delimiter_title), 30_000);
        assertNotNull("Delimiter picker shown", delimiterDialog);
        ListView delimiterList = find(delimiterDialog, ListView.class);
        assertNotNull("Delimiter list present", delimiterList);
        List<String> options = new ArrayList<>();
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < delimiterList.getAdapter().getCount(); i++) {
                options.add(String.valueOf(delimiterList.getAdapter().getItem(i)));
            }
        });
        assertEquals("Delimiter options",
                java.util.Arrays.asList(
                        context.getString(R.string.sqlite_delimiter_comma),
                        context.getString(R.string.sqlite_delimiter_semicolon),
                        context.getString(R.string.sqlite_delimiter_tab)),
                options);

        instrumentation.runOnMainSync(() -> delimiterList.performItemClick(
                delimiterList.getAdapter().getView(1, null, delimiterList), 1,
                delimiterList.getAdapter().getItemId(1)));
        instrumentation.waitForIdleSync();
        assertEquals("Delimiter field updated to semicolon", ';', delimiterField());

        // Back out of the system document picker the export launch opened
        // (key injection into another app is denied; the accessibility
        // global-back action is the cross-app route, cf. §8.116), then the
        // viewer must hold window focus again.
        instrumentation.getUiAutomation().performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
        long focusDeadline = SystemClock.uptimeMillis() + 15_000;
        boolean focused = false;
        while (SystemClock.uptimeMillis() < focusDeadline) {
            AtomicReference<Boolean> hasFocus = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> hasFocus.set(host.hasWindowFocus()));
            if (Boolean.TRUE.equals(hasFocus.get())) {
                focused = true;
                break;
            }
            Thread.sleep(250);
        }
        assertTrue("Viewer regained window focus after picker back", focused);
        pollPageInfo("1 / 3", 15_000);
    }

    private char delimiterField() throws Exception {
        AtomicReference<Character> value = new AtomicReference<>((char) 0);
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = SqliteViewerActivity.class.getDeclaredField("delimiter");
                field.setAccessible(true);
                value.set(field.getChar(host));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    private void clickPageView() throws Exception {
        String description = context.getString(R.string.sqlite_page_size_title);
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findByContentDescription(decor, description));
            });
            if (found.get() != null) {
                instrumentation.runOnMainSync(() -> found.get().performClick());
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Page view not found");
    }

    private void pollPageInfo(String expected, long timeoutMs) throws Exception {
        String description = context.getString(R.string.sqlite_page_size_title);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<String> current = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                View pageView = findByContentDescription(decor, description);
                if (pageView instanceof TextView textView) {
                    current.set(textView.getText().toString());
                }
            });
            seen = current.get();
            if (expected.equals(seen)) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Page info not '" + expected + "': " + seen);
    }

    private View pollByContentDescription(String description, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findByContentDescription(decor, description));
            });
            if (found.get() != null) return found.get();
            Thread.sleep(250);
        }
        return null;
    }

    private static View findByContentDescription(View view, String description) {
        if (description.contentEquals(
                view.getContentDescription() == null ? "" : view.getContentDescription())) {
            return view;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByContentDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    return root;
                }
            }
            Thread.sleep(200);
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

    private static android.app.Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof android.app.Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof android.app.Activity activity ? activity : null;
    }
}
