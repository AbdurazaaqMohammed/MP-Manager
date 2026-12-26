package io.github.abdurazaaqmohammed.feature.sqlite;

import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * SQLite table picker (§8.156, #162): shared BaseDialog construction via
 * DialogUtil.showHorizontal. Drives the real viewer on a two-table fixture:
 * opens the picker from the table button, asserts labels + checked row for
 * the current table, selects the other table (button label + rendered row
 * follow), then reopens and cancels with the table unchanged.
 */
@SdkSuppress(minSdkVersion = 29)
public class SqliteTablePickerInstrumentedTest {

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
        fixtureDir = new File(context.getCacheDir(), "sqlite-table-picker-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "people.db");
        if (fixture.exists()) fixture.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(fixture, null);
        db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT)");
        db.execSQL("INSERT INTO people (id, name) VALUES (1, 'ada')");
        db.execSQL("CREATE TABLE pets (id INTEGER PRIMARY KEY, name TEXT)");
        db.execSQL("INSERT INTO pets (id, name) VALUES (1, 'rex')");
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

    @Test public void tablePickerSelectsOtherTableAndCancelKeepsCurrent()
            throws Exception {
        // Initial table (people, first created) rendered + button labeled.
        pollTableButtonTextStartsWith("people", 30_000);
        pollTextViewInDecor("ada", 30_000);

        clickTableButton();
        View dialog = pollDialog(context.getString(R.string.sqlite_choose_table), 30_000);
        assertNotNull("Table picker shown", dialog);
        ListView list = find(dialog, ListView.class);
        assertNotNull("Picker list present", list);

        List<String> labels = new ArrayList<>();
        AtomicReference<Integer> checked = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < list.getAdapter().getCount(); i++) {
                labels.add(String.valueOf(list.getAdapter().getItem(i)));
            }
            checked.set(list.getCheckedItemPosition());
        });
        assertTrue("At least the two fixture tables listed: " + labels,
                labels.size() >= 2);
        assertTrue("People label present: " + labels,
                labels.stream().anyMatch(s -> s.startsWith("people")));
        assertTrue("Pets label present: " + labels,
                labels.stream().anyMatch(s -> s.startsWith("pets")));
        int peopleIndex = indexOfStartingWith(labels, "people");
        int petsIndex = indexOfStartingWith(labels, "pets");
        assertEquals("Current table (people) checked", peopleIndex, (int) checked.get());

        // Select pets: dialog dismisses, button + rendered row follow.
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(petsIndex, null, list), petsIndex,
                list.getAdapter().getItemId(petsIndex)));
        instrumentation.waitForIdleSync();
        assertTrue("Picker dismissed after selection",
                pollDialog(context.getString(R.string.sqlite_choose_table), 5_000) == null);
        pollTableButtonTextStartsWith("pets", 15_000);
        pollTextViewInDecor("rex", 15_000);

        // Reopen and Cancel: table unchanged.
        clickTableButton();
        View dialog2 = pollDialog(context.getString(R.string.sqlite_choose_table), 30_000);
        assertNotNull("Table picker shown again", dialog2);
        instrumentation.runOnMainSync(() -> {
            View cancel = dialog2.findViewById(android.R.id.button2);
            assertNotNull("Cancel button present", cancel);
            cancel.performClick();
        });
        instrumentation.waitForIdleSync();
        Thread.sleep(1_000);
        assertEquals("Table unchanged after Cancel", "pets",
                tableButtonText().trim().split(" ")[0].trim());
    }

    private void clickTableButton() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findButtonByTextPrefix(decor));
            });
            if (found.get() != null && found.get().isEnabled()) {
                instrumentation.runOnMainSync(() -> found.get().performClick());
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Table button never clickable");
    }

    private View findButtonByTextPrefix(View view) {
        if (view instanceof android.widget.Button button
                && button.getText() != null
                && (button.getText().toString().startsWith("people")
                        || button.getText().toString().startsWith("pets")
                        || button.getText().toString().equals(
                                context.getString(R.string.sqlite_choose_table)))) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findButtonByTextPrefix(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private String tableButtonText() throws Exception {
        AtomicReference<String> text = new AtomicReference<>("");
        instrumentation.runOnMainSync(() -> {
            View decor = host.getWindow().getDecorView();
            View button = findButtonByTextPrefix(decor);
            if (button instanceof TextView textView) text.set(textView.getText().toString());
        });
        return text.get();
    }

    private void pollTableButtonTextStartsWith(String prefix, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            seen = tableButtonText();
            if (seen != null && seen.startsWith(prefix)) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Table button not starting with '" + prefix
                + "': " + seen);
    }

    private void pollTextViewInDecor(String text, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> found = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findTextViewContaining(decor, text) != null);
            });
            if (Boolean.TRUE.equals(found.get())) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Cell text not rendered: " + text);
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

    private static int indexOfStartingWith(List<String> items, String prefix) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).startsWith(prefix)) return i;
        }
        return -1;
    }

    private static TextView findTextViewContaining(View view, String needle) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().toString().contains(needle)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewContaining(group.getChildAt(i), needle);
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

    private static android.app.Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof android.app.Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof android.app.Activity activity ? activity : null;
    }
}
