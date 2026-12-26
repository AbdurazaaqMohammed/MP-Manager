package io.github.abdurazaaqmohammed.feature.sqlite;

import io.github.abdurazaaqmohammed.ui.database.SqliteQueryActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * SQLite query console (§8.167, #162 query surface): MpFields outlined
 * query input, run/history controls, and the open-failure / query-error /
 * history dialogs on shared BaseDialog construction. Drives the real
 * activity on a fixture database: SELECT renders a result row, history
 * picker restores the query, invalid SQL lands on the migrated error
 * dialog, and a garbage fixture lands on the migrated open-failure dialog.
 * Also checks app-font chrome, intentional monospace SQL/data, and measured
 * Run/History targets across light/dark/black with default and bundled fonts.
 */
@SdkSuppress(minSdkVersion = 29)
public class SqliteQueryConsoleInstrumentedTest {

    private static final String SELECT_SQL = "SELECT id, name, NULL AS note FROM people";
    private static final String UPDATE_SQL = "UPDATE people SET name = 'grace' WHERE id = 1";
    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SqliteQueryActivity host;
    private File fixture;
    private File garbage;
    private File fixtureDir;
    private SharedPreferences historyPrefs;
    private Map<String, ?> historyBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        historyPrefs = context.getSharedPreferences("sqlite_query_history", Context.MODE_PRIVATE);
        historyBefore = new HashMap<>(historyPrefs.getAll());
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
        assertTrue("History preferences isolated", historyPrefs.edit().clear().commit());
    }

    @After public void tearDown() {
        finishHost();
        if (historyPrefs != null && historyBefore != null) {
            restorePreferences(historyPrefs, historyBefore);
        }
        if (fixtureDir != null && fixtureDir.exists()) {
            File[] files = fixtureDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            fixtureDir.delete();
        }
    }

    @Test public void programmaticChromeFontsAndTargetsAcrossBuiltInThemes() throws Exception {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        SharedPreferences packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        Map<String, ?> defaultsBefore = new HashMap<>(prefs.getAll());
        Map<String, ?> packsBefore = new HashMap<>(packPrefs.getAll());
        File fontFile = new File(fixtureDir, "chrome-font.ttf");
        try {
            instrumentation.runOnMainSync(() -> ThemePacks.deactivate(context));
            try (java.io.InputStream in = context.getAssets().open("fonts/mono.ttf");
                 java.io.OutputStream out = Files.newOutputStream(fontFile.toPath())) {
                in.transferTo(out);
            }
            for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                    BuiltInThemes.BLACK_ID}) {
                Map<String, Integer> defaultStyles = new HashMap<>();
                for (boolean custom : new boolean[]{false, true}) {
                    finishHost();
                    assertTrue("History reset for appearance case", historyPrefs.edit().clear().commit());
                    // Each case starts with the same real data, including the mutation below.
                    try (SQLiteDatabase db = SQLiteDatabase.openDatabase(fixture.getAbsolutePath(),
                            null, SQLiteDatabase.OPEN_READWRITE)) {
                        db.execSQL("UPDATE people SET name = 'ada' WHERE id = 1");
                    }
                    SharedPreferences.Editor edit = prefs.edit().putString(ThemeRegistry.PREF_KEY, theme)
                            .remove(ThemeRegistry.ACCENT_PREF_KEY)
                            .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY);
                    if (custom) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
                    else edit.remove(AppFont.PREF_KEY);
                    assertTrue("Appearance preferences saved", edit.commit());
                    instrumentation.runOnMainSync(() -> {
                        AppFont.invalidate();
                        ThemeRegistry.reload(context);
                    });
                    launch(fixture);
                    pollConsoleReady();
                    Typeface regular = custom ? AppFont.typeface(host) : Typeface.DEFAULT;
                    assertNotNull("Selected font loaded", regular);
                    if (custom) {
                        assertTrue("Bundled font differs from the system default", !Typeface.DEFAULT.equals(regular));
                        assertTrue("Bundled font differs from the SQL/data font", !Typeface.MONOSPACE.equals(regular));
                    }
                    instrumentation.runOnMainSync(() -> {
                        assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
                        assertEquals("Requested night mode applied",
                                BuiltInThemes.LIGHT_ID.equals(theme)
                                        ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES,
                                host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
                        assertConsoleChrome(regular, custom, defaultStyles);
                        TextView empty = queryField("emptyView", TextView.class);
                        assertTrue("Initial query hint visible", empty.isShown());
                        assertEquals("Initial hint retained", context.getString(R.string.sqlite_query_hint), empty.getText());
                    });
                    exerciseQueryAndHistory(regular);
                }
            }
        } finally {
            finishHost();
            restorePreferences(prefs, defaultsBefore);
            restorePreferences(packPrefs, packsBefore);
            ThemePacks.invalidateCachedSnapshot();
            instrumentation.runOnMainSync(() -> {
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
            //noinspection ResultOfMethodCallIgnored
            fontFile.delete();
        }
    }

    private void assertConsoleChrome(Typeface regular, boolean custom,
                                     Map<String, Integer> defaultStyles) {
        MaterialToolbar toolbar = find(host.getWindow().getDecorView(), MaterialToolbar.class);
        assertNotNull("Console toolbar present", toolbar);
        for (String text : new String[]{context.getString(R.string.sqlite_query_title), fixture.getName()}) {
            TextView label = findTextExact(toolbar, text);
            assertNotNull("Toolbar text retained: " + text, label);
            assertThemedFont(text, label, regular, custom, defaultStyles);
        }
        for (String name : new String[]{"runButton", "historyButton"}) {
            TextView action = queryField(name, TextView.class);
            assertThemedFont(name, action, regular, custom, defaultStyles);
            assertTargetFits(action);
        }
        assertEquals("Run label retained", context.getString(R.string.sqlite_run),
                queryField("runButton", TextView.class).getText());
        assertEquals("History label retained", context.getString(R.string.sqlite_history),
                queryField("historyButton", TextView.class).getText());
        assertEquals("Result info follows selected font", regular, queryField("resultInfo", TextView.class).getTypeface());
        assertEquals("Empty state follows selected font", regular, queryField("emptyView", TextView.class).getTypeface());
        TextInputEditText input = queryField("input", TextInputEditText.class);
        assertSame("SQL input keeps monospace", Typeface.MONOSPACE, input.getTypeface());
        assertTrue("Query min lines retained", input.getMinLines() >= 5);
    }

    private static void assertThemedFont(String name, TextView text, Typeface regular,
                                        boolean custom, Map<String, Integer> defaultStyles) {
        assertNotNull(name + " has a typeface", text.getTypeface());
        if (custom) {
            assertNotNull(name + " has a default-theme style", defaultStyles.get(name));
            int style = defaultStyles.get(name);
            assertEquals(name + " preserves theme emphasis", style, text.getTypeface().getStyle());
            assertEquals(name + " follows selected font", Typeface.create(regular, style), text.getTypeface());
        } else {
            // Toolbar/button defaults come from their Material text appearances.
            defaultStyles.put(name, text.getTypeface().getStyle());
        }
    }

    private void exerciseQueryAndHistory(Typeface regular) throws Exception {
        TextInputEditText input = queryField("input", TextInputEditText.class);
        setQuery(input, SELECT_SQL);
        // Touch the newly enlarged area, below the old compact action bounds.
        tapBottomOf(queryField("runButton", View.class));
        pollPeopleResult("ada");
        assertResultFonts(regular, "ada");

        restoreSelectFromHistory(input, SELECT_SQL);
        setQuery(input, UPDATE_SQL);
        tapBottomOf(queryField("runButton", View.class));
        pollChangedResult();
        instrumentation.runOnMainSync(() -> {
            TextView empty = queryField("emptyView", TextView.class);
            assertEquals("Visible changed state follows selected font", regular, empty.getTypeface());
            assertEquals("Changed message retained", context.getString(R.string.sqlite_query_changed), empty.getText());
            assertEquals("Affected-row info retained", "1 row affected", queryField("resultInfo", TextView.class).getText());
            assertEquals("Affected-row info follows selected font", regular, queryField("resultInfo", TextView.class).getTypeface());
            assertEquals("Mutation hides results", View.GONE, queryField("resultScroll", View.class).getVisibility());
            assertTargetFits(queryField("runButton", View.class));
            assertTargetFits(queryField("historyButton", View.class));
        });

        restoreSelectFromHistory(input, UPDATE_SQL, SELECT_SQL);
        tapBottomOf(queryField("runButton", View.class));
        pollPeopleResult("grace");
        assertResultFonts(regular, "grace");
        // Re-running a saved query moves it to the front without duplication.
        restoreSelectFromHistory(input, SELECT_SQL, UPDATE_SQL);
    }

    private void restoreSelectFromHistory(TextInputEditText input, String... expected) throws Exception {
        setQuery(input, "");
        tapBottomOf(queryField("historyButton", View.class));
        View history = pollDialog(context.getString(R.string.sqlite_history), 15_000);
        assertNotNull("History target opens picker", history);
        ListView list = find(history, ListView.class);
        assertNotNull("History choices present", list);
        instrumentation.runOnMainSync(() -> {
            assertEquals("History count reflects successful queries without duplicates", expected.length, list.getAdapter().getCount());
            int selectIndex = -1;
            for (int i = 0; i < expected.length; i++) {
                assertEquals("Most recent queries come first", expected[i], String.valueOf(list.getAdapter().getItem(i)));
                if (SELECT_SQL.equals(expected[i])) selectIndex = i;
            }
            assertTrue("SELECT history entry present", selectIndex >= 0);
            assertTrue("History selection dispatched", list.performItemClick(
                    list.getAdapter().getView(selectIndex, null, list), selectIndex,
                    list.getAdapter().getItemId(selectIndex)));
        });
        instrumentation.waitForIdleSync();
        pollInputText(input, SELECT_SQL, 15_000);
        pollConsoleReady();
        instrumentation.runOnMainSync(() -> {
            assertEquals("History selection moves caret to query end", SELECT_SQL.length(), input.getSelectionStart());
            assertEquals("History selection has no selected range", SELECT_SQL.length(), input.getSelectionEnd());
            assertTrue("History picker dismissed after selection", !history.isShown());
            assertSame("Restored SQL keeps monospace", Typeface.MONOSPACE, input.getTypeface());
        });
    }

    private void assertResultFonts(Typeface regular, String expectedName) {
        instrumentation.runOnMainSync(() -> {
            TableLayout results = queryField("resultTable", TableLayout.class);
            assertEquals("Header plus one result row", 2, results.getChildCount());
            TableRow header = (TableRow) results.getChildAt(0);
            assertFullyVisible(header);
            assertEquals("All result columns retained", 3, header.getChildCount());
            String[] columns = {"id", "name", "note"};
            for (int c = 0; c < columns.length; c++) {
                TextView label = (TextView) header.getChildAt(c);
                assertEquals("Column name retained", columns[c], label.getText());
                assertEquals("Column heading follows bold selected font", Typeface.create(regular, Typeface.BOLD), label.getTypeface());
                assertEquals("Column heading stays bold", Typeface.BOLD, label.getTypeface().getStyle());
                assertFullyVisible(label);
                assertTextFits(label);
            }
            TableRow row = (TableRow) results.getChildAt(1);
            assertFullyVisible(row);
            assertEquals("All result values retained", 3, row.getChildCount());
            assertEquals("ID retained", "1", ((TextView) row.getChildAt(0)).getText());
            assertEquals("Query reflects database contents", expectedName, ((TextView) row.getChildAt(1)).getText());
            for (int c = 0; c < 2; c++) {
                assertSame("Non-null data keeps monospace", Typeface.MONOSPACE, ((TextView) row.getChildAt(c)).getTypeface());
            }
            for (int c = 0; c < row.getChildCount(); c++) {
                TextView value = (TextView) row.getChildAt(c);
                assertFullyVisible(value);
                assertTextFits(value);
            }
            TextView nullCell = (TextView) row.getChildAt(2);
            assertEquals("NULL placeholder retained", "NULL", nullCell.getText());
            assertEquals("NULL follows italic selected font", Typeface.create(regular, Typeface.ITALIC), nullCell.getTypeface());
            assertEquals("NULL keeps italic emphasis", Typeface.ITALIC, nullCell.getTypeface().getStyle());
            assertEquals("NULL stays muted", 0.55f, nullCell.getAlpha(), 0.001f);
            assertEquals("Row-count info retained", "1 row", queryField("resultInfo", TextView.class).getText());
            assertEquals("Row-count info follows selected font", regular, queryField("resultInfo", TextView.class).getTypeface());
            assertEquals("Rows hide the empty state", View.GONE, queryField("emptyView", View.class).getVisibility());
            assertTrue("Result scroller shown", queryField("resultScroll", View.class).isShown());
            assertTargetFits(queryField("runButton", View.class));
            assertTargetFits(queryField("historyButton", View.class));
        });
    }

    private void pollConsoleReady() throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                View run = queryField("runButton", View.class);
                View history = queryField("historyButton", View.class);
                ready.set(host.hasWindowFocus() && run.isEnabled() && history.isEnabled()
                        && run.isLaidOut() && !run.isLayoutRequested()
                        && history.isLaidOut() && !history.isLayoutRequested());
            });
            if (ready.get()) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Console actions did not become ready");
    }

    private void pollPeopleResult(String expectedName) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                TableLayout results = queryField("resultTable", TableLayout.class);
                if (results.getChildCount() != 2 || results.isLayoutRequested()
                        || !queryField("runButton", View.class).isEnabled()) return;
                TableRow row = (TableRow) results.getChildAt(1);
                ready.set(row.isLaidOut() && !row.isLayoutRequested() && row.getChildCount() == 3
                        && expectedName.contentEquals(((TextView) row.getChildAt(1)).getText()));
            });
            if (ready.get()) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Result did not show name " + expectedName);
    }

    private void pollChangedResult() throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                TextView empty = queryField("emptyView", TextView.class);
                ready.set(empty.isShown() && empty.isLaidOut() && !empty.isLayoutRequested()
                        && context.getString(R.string.sqlite_query_changed).contentEquals(empty.getText())
                        && queryField("resultTable", TableLayout.class).getChildCount() == 0
                        && queryField("runButton", View.class).isEnabled());
            });
            if (ready.get()) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Changed result did not show its empty state");
    }

    private void assertTargetFits(View view) {
        int min48 = Math.round(48 * host.getResources().getDisplayMetrics().density);
        assertTrue("Measured target width is at least 48dp", view.getWidth() >= min48);
        assertTrue("Measured target height is at least 48dp", view.getHeight() >= min48);
        assertFullyVisible(view);
        if (view instanceof TextView text) assertTextFits(text);
    }

    private static void assertFullyVisible(View view) {
        assertTrue("View has measured width", view.getWidth() > 0);
        assertTrue("View has measured height", view.getHeight() > 0);
        Rect visible = new Rect();
        assertTrue("View is visible", view.getGlobalVisibleRect(visible));
        assertEquals("View fits without horizontal clipping", view.getWidth(), visible.width());
        assertEquals("View fits without vertical clipping", view.getHeight(), visible.height());
    }

    private static void assertTextFits(TextView text) {
        assertNotNull("Text laid out: " + text.getText(), text.getLayout());
        for (int line = 0; line < text.getLineCount(); line++) {
            assertEquals("Text fits without ellipsis: " + text.getText(), 0, text.getLayout().getEllipsisCount(line));
        }
        assertTrue("Text fits vertically: " + text.getText(), text.getLayout().getHeight()
                <= text.getHeight() - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom());
    }

    private void tapBottomOf(View view) {
        float[] point = new float[2];
        instrumentation.runOnMainSync(() -> {
            assertTargetFits(view);
            assertTrue("Action enabled before touch", view.isEnabled());
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            point[0] = at[0] + view.getWidth() / 2f;
            point[1] = at[1] + view.getHeight() - 2 * host.getResources().getDisplayMetrics().density;
        });
        long downTime = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action,
                    point[0], point[1], 0);
            try { instrumentation.sendPointerSync(event); }
            finally { event.recycle(); }
        }
        instrumentation.waitForIdleSync();
    }

    private <T> T queryField(String name, Class<T> type) {
        try {
            Field field = SqliteQueryActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return type.cast(field.get(host));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void restorePreferences(SharedPreferences preferences, Map<String, ?> values) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof String text) edit.putString(key, text);
            else if (value instanceof Boolean flag) edit.putBoolean(key, flag);
            else if (value instanceof Integer number) edit.putInt(key, number);
            else if (value instanceof Long number) edit.putLong(key, number);
            else if (value instanceof Float number) edit.putFloat(key, number);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add((String) item);
                edit.putStringSet(key, strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }

    private static TextView findTextExact(View view, String text) {
        if (view instanceof TextView label && text.contentEquals(label.getText())) return label;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextExact(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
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
