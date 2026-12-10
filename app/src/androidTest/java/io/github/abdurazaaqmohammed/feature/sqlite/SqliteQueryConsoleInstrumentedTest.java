package io.github.abdurazaaqmohammed.feature.sqlite;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Typeface;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * SQLite query console (§8.167, #162 query surface): MpFields outlined
 * query input, run/history controls, and the open-failure / query-error /
 * history dialogs on shared BaseDialog construction. Drives the real
 * activity on a fixture database: SELECT renders a result row, history
 * picker restores the query, invalid SQL lands on the migrated error
 * dialog, and a garbage fixture lands on the migrated open-failure dialog.
 */
@SdkSuppress(minSdkVersion = 29)
public class SqliteQueryConsoleInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SqliteQueryActivity host;
    private File fixture;
    private File garbage;
    private File fixtureDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixtureDir = new File(context.getCacheDir(), "sqlite-query-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "people.db");
        garbage = new File(fixtureDir, "garbage.db");
        if (fixture.exists()) fixture.delete();
        if (garbage.exists()) garbage.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(fixture, null);
        db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT)");
        db.execSQL("INSERT INTO people (id, name) VALUES (1, 'ada')");
        db.close();
        Files.write(garbage.toPath(),
                "not a sqlite database at all, just bytes"
                        .getBytes(StandardCharsets.UTF_8));
        // Isolate history prefs from other suites' runs.
        context.getSharedPreferences("sqlite_query_history", Context.MODE_PRIVATE)
                .edit().clear().commit();
    }

    @After public void tearDown() {
        finishHost();
        if (fixtureDir != null && fixtureDir.exists()) {
            File[] files = fixtureDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            fixtureDir.delete();
        }
    }

    @Test public void queryRunHistoryErrorAndOpenFailureDialogs() throws Exception {
        launch(fixture);

        TextInputLayout inputLayout = pollInputLayout(30_000);
        assertNotNull("Query input layout present", inputLayout);
        assertEquals("Query hint",
                context.getString(R.string.sqlite_query_hint),
                inputLayout.getHint() == null ? null : inputLayout.getHint().toString());
        assertEquals("Query field outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE,
                inputLayout.getBoxBackgroundMode());
        TextInputEditText input = (TextInputEditText) inputLayout.getEditText();
        assertNotNull("Query edit present", input);
        assertSame("Monospace query typeface", Typeface.MONOSPACE, input.getTypeface());
        assertTrue("Query min lines preserved: " + input.getMinLines(),
                input.getMinLines() >= 5);

        // Run a SELECT: result row renders.
        setQuery(input, "SELECT name FROM people");
        clickButtonByText(context.getString(R.string.sqlite_run));
        pollTextInDecor("ada", 30_000);
        pollTextInDecor("name", 15_000);

        // History: picker lists the executed query; selection restores it.
        setQuery(input, "");
        clickButtonByText(context.getString(R.string.sqlite_history));
        View history = pollDialog(context.getString(R.string.sqlite_history), 30_000);
        assertNotNull("History dialog shown", history);
        ListView historyList = find(history, ListView.class);
        assertNotNull("History list present", historyList);
        instrumentation.runOnMainSync(() -> historyList.performItemClick(
                historyList.getAdapter().getView(0, null, historyList), 0,
                historyList.getAdapter().getItemId(0)));
        instrumentation.waitForIdleSync();
        pollInputText(input, "SELECT name FROM people", 15_000);

        // Invalid SQL: migrated error dialog with the formatted message.
        setQuery(input, "SELEC oops FROM people");
        clickButtonByText(context.getString(R.string.sqlite_run));
        View error = pollDialog(context.getString(R.string.sqlite_query_title), 30_000);
        assertNotNull("Query error dialog shown", error);
        TextView errorMessage = error.findViewById(android.R.id.message);
        assertNotNull("Query error message present", errorMessage);
        assertTrue("Error message formatted: " + errorMessage.getText(),
                errorMessage.getText().toString().contains("SQL error"));
        clickButton(error, android.R.id.button1);
        assertTrue("Error dialog dismissed on OK",
                pollDialog(context.getString(R.string.sqlite_query_title), 5_000) == null);

        // Open failure: garbage fixture lands on the migrated dialog whose
        // OK closes the activity.
        finishHost();
        launch(garbage);
        View openFailure = pollDialog(
                context.getString(R.string.sqlite_query_title), 30_000);
        assertNotNull("Open-failure dialog shown", openFailure);
        clickButton(openFailure, android.R.id.button1);
        pollFinishingOrDestroyed(host, 15_000);
    }

    private void launch(File dbFile) throws Exception {
        Intent intent = new Intent(context, SqliteQueryActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(SqliteQueryActivity.EXTRA_DB_PATH, dbFile.getAbsolutePath())
                .putExtra(SqliteQueryActivity.EXTRA_ORIGINAL_PATH, dbFile.getAbsolutePath())
                .putExtra(SqliteQueryActivity.EXTRA_DISPLAY_NAME, dbFile.getName());
        host = (SqliteQueryActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    private void finishHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void setQuery(TextInputEditText input, String sql) throws Exception {
        instrumentation.runOnMainSync(() -> input.setText(sql));
        instrumentation.waitForIdleSync();
    }

    private void pollInputText(TextInputEditText input, String expected, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<String> current = new AtomicReference<>();
            instrumentation.runOnMainSync(() ->
                    current.set(input.getText() == null ? "" : input.getText().toString()));
            seen = current.get();
            if (expected.equals(seen)) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Input text not '" + expected + "': " + seen);
    }

    private TextInputLayout pollInputLayout(long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String hint = context.getString(R.string.sqlite_query_hint);
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<TextInputLayout> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findLayoutByHint(decor, hint));
            });
            if (found.get() != null) return found.get();
            Thread.sleep(250);
        }
        return null;
    }

    private static TextInputLayout findLayoutByHint(View view, String hint) {
        if (view instanceof TextInputLayout layout && layout.getHint() != null
                && hint.contentEquals(layout.getHint())) {
            return layout;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextInputLayout found = findLayoutByHint(group.getChildAt(i), hint);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void clickButtonByText(String text) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findButtonByText(decor, text));
            });
            if (found.get() != null && found.get().isEnabled()) {
                instrumentation.runOnMainSync(() -> found.get().performClick());
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Button never enabled: " + text);
    }

    private static View findButtonByText(View view, String text) {
        if (view instanceof android.widget.Button button
                && button.getText() != null
                && text.equals(button.getText().toString())) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findButtonByText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private void pollTextInDecor(String text, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> found = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                TextView candidate = findTextViewContaining(decor, text);
                found.set(candidate != null && candidate.isShown());
            });
            if (Boolean.TRUE.equals(found.get())) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Text not rendered: " + text);
    }

    private void pollFinishingOrDestroyed(SqliteQueryActivity activity, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() ->
                    done.set(activity.isFinishing() || activity.isDestroyed()));
            if (Boolean.TRUE.equals(done.get())) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Activity did not begin finishing after OK");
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
