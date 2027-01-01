package io.github.abdurazaaqmohammed.feature.sqlite;

import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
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
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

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

    private static final String CREATE_SQL =
            "CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT)";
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
        db.execSQL(CREATE_SQL);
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

        launchFixtureHost();
    }

    @After public void tearDown() {
        closeFixtureHost();
        if (fixtureDir != null && fixtureDir.exists()) {
            File[] files = fixtureDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            fixtureDir.delete();
        }
    }

    /** Real font selection and measured targets, including rebuilt grid and tab content. */
    @Test public void programmaticChromeFontsAndTargetsAcrossBuiltInThemes() throws Exception {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        SharedPreferences packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        Map<String, ?> defaultsBefore = new HashMap<>(prefs.getAll());
        Map<String, ?> packsBefore = new HashMap<>(packPrefs.getAll());
        File fontFile = new File(fixtureDir, "chrome-font.ttf");
        try {
            closeFixtureHost();
            instrumentation.runOnMainSync(() -> ThemePacks.deactivate(context));
            try (java.io.InputStream in = context.getAssets().open("fonts/mono.ttf");
                 java.io.OutputStream out = java.nio.file.Files.newOutputStream(fontFile.toPath())) {
                in.transferTo(out);
            }
            for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                    BuiltInThemes.BLACK_ID}) {
                for (boolean custom : new boolean[]{false, true}) {
                    closeFixtureHost();
                    SharedPreferences.Editor edit = prefs.edit().putString(ThemeRegistry.PREF_KEY, theme)
                            .remove(ThemeRegistry.ACCENT_PREF_KEY)
                            .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY);
                    if (custom) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
                    else edit.remove(AppFont.PREF_KEY);
                    assertTrue("Appearance preferences saved", edit.commit());
                    instrumentation.runOnMainSync(() -> ThemeRegistry.reload(context));
                    launchFixtureHost();
                    pollPageInfo("1 / 2", 30_000);
                    pollGridFirstId("1", 100);
                    Typeface regular = custom ? AppFont.typeface(host) : Typeface.DEFAULT;
                    assertNotNull("Selected font loaded", regular);
                    if (custom) assertTrue("Fixture uses a distinct font", !Typeface.DEFAULT.equals(regular));
                    instrumentation.runOnMainSync(() -> {
                        assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
                        assertEquals("Requested night mode applied",
                                BuiltInThemes.LIGHT_ID.equals(theme)
                                        ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES,
                                host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
                    });
                    assertGridFontsAndTargets(regular);
                    exercisePagerSortAndFilter(regular);
                    assertStructureAndInfoFonts(regular);
                }
            }
        } finally {
            closeFixtureHost();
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

    private void exercisePagerSortAndFilter(Typeface regular) throws Exception {
        // Touch the newly enlarged area below the pager text, then really re-paginate.
        tapBottomOf(viewerField("pageView", TextView.class));
        View picker = pollDialog(context.getString(R.string.sqlite_page_size_title), 15_000);
        assertNotNull("Pager touch opens its picker", picker);
        ListView list = find(picker, ListView.class);
        assertNotNull("Page-size choices present", list);
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(0, null, list), 0, list.getAdapter().getItemId(0)));
        instrumentation.waitForIdleSync();
        pollPageInfo("1 / 3", 15_000);
        pollGridFirstId("1", 50);
        clickViewerAction("nextButton");
        pollPageInfo("2 / 3", 15_000);
        pollGridFirstId("51", 50);
        clickViewerAction("previousButton");
        pollPageInfo("1 / 3", 15_000);
        pollGridFirstId("1", 50);

        clickViewerAction("tableButton");
        View tables = pollDialog(context.getString(R.string.sqlite_choose_table), 15_000);
        assertNotNull("Enlarged table action still opens the picker", tables);
        instrumentation.runOnMainSync(() -> tables.findViewById(android.R.id.button2).performClick());
        instrumentation.waitForIdleSync();

        clickIdHeader();
        pollIdSortIndicator("\u25B2");
        clickIdHeader();
        pollIdSortIndicator("\u25BC");
        pollGridFirstId("120", 50);
        assertGridFontsAndTargets(regular);

        TextInputLayout search = viewerField("searchLayout", TextInputLayout.class);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Search keeps its label", context.getString(R.string.sqlite_search_hint), search.getHint());
            assertEquals("Search is outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE, search.getBoxBackgroundMode());
            assertNotNull("Search icon retained", search.getStartIconDrawable());
            assertEquals("Clear-text icon retained", TextInputLayout.END_ICON_CLEAR_TEXT, search.getEndIconMode());
            assertTrue("Search uses the shared editor", search.getEditText() instanceof TextInputEditText);
            assertEquals("Search follows selected font", regular, search.getEditText().getTypeface());
            search.getEditText().setText("zzz-no-match");
        });
        // SQLite keeps one page for an open table, including a zero-match filter.
        pollNoMatches();
        pollPageInfo("1 / 1", 15_000);
        instrumentation.runOnMainSync(() -> {
            TextView empty = viewerField("emptyView", TextView.class);
            assertTrue("No-match state visible", empty.isShown());
            assertEquals("No-match message retained", context.getString(R.string.sqlite_no_matches), empty.getText());
            assertEquals("Visible empty state follows selected font", regular, empty.getTypeface());
            assertEquals("Filtered rows removed", 0, viewerField("dataTable", TableLayout.class).getChildCount());
            search.getEditText().setText("person120");
        });
        pollPageInfo("1 / 1", 15_000);
        pollGridFirstId("120", 1);
        assertGridFontsAndTargets(regular);
        instrumentation.runOnMainSync(() -> search.getEditText().setText(""));
        pollPageInfo("1 / 3", 15_000);
        pollGridFirstId("120", 50);
        assertGridFontsAndTargets(regular);
    }

    private void assertGridFontsAndTargets(Typeface regular) {
        instrumentation.runOnMainSync(() -> {
            Typeface bold = Typeface.create(regular, Typeface.BOLD);
            for (String name : new String[]{"infoView", "readonlyView", "emptyView"}) {
                assertEquals(name + " follows selected font", regular, viewerField(name, TextView.class).getTypeface());
            }
            for (String name : new String[]{"tableButton", "schemaButton", "consoleButton", "toolsButton",
                    "previousButton", "pageView", "nextButton", "addButton", "saveButton"}) {
                assertTargetFits(viewerField(name, View.class));
            }
            TextView pager = viewerField("pageView", TextView.class);
            assertEquals("Pager keeps monospace", Typeface.MONOSPACE, pager.getTypeface());
            TableRow headers = (TableRow) viewerField("headerTable", TableLayout.class).getChildAt(0);
            assertEquals("Index plus both headers present", 3, headers.getChildCount());
            assertEquals("Index heading follows bold font", bold, ((TextView) headers.getChildAt(0)).getTypeface());
            for (int c = 1; c < headers.getChildCount(); c++) {
                LinearLayout header = (LinearLayout) headers.getChildAt(c);
                assertTargetFits(header);
                assertEquals("Column name follows bold font", bold, ((TextView) header.getChildAt(0)).getTypeface());
                assertEquals("Column name remains bold", Typeface.BOLD,
                        ((TextView) header.getChildAt(0)).getTypeface().getStyle());
                assertEquals("Column type follows selected font", regular, ((TextView) header.getChildAt(1)).getTypeface());
            }
            TableRow first = (TableRow) viewerField("dataTable", TableLayout.class).getChildAt(0);
            for (int c = 0; c < first.getChildCount(); c++) assertTargetFits(first.getChildAt(c));
            assertEquals("Row action keeps bold monospace", Typeface.create(Typeface.MONOSPACE, Typeface.BOLD),
                    ((TextView) first.getChildAt(0)).getTypeface());
            assertEquals("Numeric cell keeps monospace", Typeface.MONOSPACE, ((TextView) first.getChildAt(1)).getTypeface());
            assertEquals("Text cell keeps existing system font", Typeface.DEFAULT, ((TextView) first.getChildAt(2)).getTypeface());
        });
    }

    private void assertStructureAndInfoFonts(Typeface regular) throws Exception {
        selectTab(1);
        instrumentation.runOnMainSync(() -> {
            LinearLayout body = viewerField("structureBody", LinearLayout.class);
            TextView summary = findTextExact(body, host.getResources().getQuantityString(
                    R.plurals.sqlite_structure_summary, 2, 2));
            assertNotNull("Structure summary present", summary);
            assertEquals("Structure summary follows selected font", regular, summary.getTypeface());
            TableLayout fields = find(body, TableLayout.class);
            assertNotNull("Structure field table present", fields);
            assertEquals("Structure shows both fields", 3, fields.getChildCount());
            for (int r = 0; r < fields.getChildCount(); r++) {
                TableRow row = (TableRow) fields.getChildAt(r);
                for (int c = 0; c < row.getChildCount(); c++) {
                    assertEquals("Structure labels preserve font and emphasis",
                            r == 0 ? Typeface.create(regular, Typeface.BOLD) : regular,
                            ((TextView) row.getChildAt(c)).getTypeface());
                }
            }
            TextView heading = findTextExact(body, context.getString(R.string.sqlite_table_definition));
            assertNotNull("Definition heading present", heading);
            assertEquals("Definition heading follows bold font", Typeface.create(regular, Typeface.BOLD), heading.getTypeface());
            TextView sql = findTextExact(body, CREATE_SQL);
            assertNotNull("Table definition retained", sql);
            assertEquals("SQL keeps monospace", Typeface.MONOSPACE, sql.getTypeface());
            assertTrue("SQL stays selectable", sql.isTextSelectable());
            TextView copy = findTextExact(body, context.getString(R.string.sqlite_copy_sql));
            assertNotNull("Copy-SQL action present", copy);
            assertTargetFits(copy);
            copy.performClick();
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                    host.getSystemService(Context.CLIPBOARD_SERVICE);
            assertNotNull("Copied SQL available", clipboard.getPrimaryClip());
            assertEquals("Copy-SQL action keeps its dispatch", CREATE_SQL,
                    clipboard.getPrimaryClip().getItemAt(0).getText().toString());
        });
        selectTab(2);
        long deadline = SystemClock.uptimeMillis() + 15_000;
        boolean loaded = false;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> ready.set(findTextExact(
                    viewerField("infoBody", LinearLayout.class), "Schema objects") != null));
            if (ready.get()) { loaded = true; break; }
            Thread.sleep(200);
        }
        assertTrue("Database info loaded", loaded);
        instrumentation.runOnMainSync(() -> {
            LinearLayout body = viewerField("infoBody", LinearLayout.class);
            assertNotNull("Info retains fixture path", findTextExact(body, fixture.getAbsolutePath()));
            List<TextView> texts = new ArrayList<>();
            collectTextViews(body, texts);
            for (TextView text : texts) assertEquals("Info labels and values follow selected font", regular, text.getTypeface());
        });
        selectTab(0);
        pollGridFirstId("120", 50);
        assertGridFontsAndTargets(regular);
    }

    private void assertTargetFits(View view) {
        int min48 = Math.round(48 * host.getResources().getDisplayMetrics().density);
        assertTrue("Measured target width is at least 48dp", view.getWidth() >= min48);
        assertTrue("Measured target height is at least 48dp", view.getHeight() >= min48);
        Rect visible = new Rect();
        assertTrue("Target is visible", view.getGlobalVisibleRect(visible));
        assertEquals("Target fits without horizontal clipping", view.getWidth(), visible.width());
        assertEquals("Target fits without vertical clipping", view.getHeight(), visible.height());
        if (view instanceof TextView text && text.getLayout() != null) {
            for (int line = 0; line < text.getLineCount(); line++) {
                assertEquals("Action label fits without ellipsis", 0, text.getLayout().getEllipsisCount(line));
            }
        }
    }

    private void tapBottomOf(View view) {
        long focusDeadline = SystemClock.uptimeMillis() + 10000;
        AtomicReference<Boolean> focused = new AtomicReference<>(false);
        do {
            instrumentation.runOnMainSync(() -> focused.set(host.hasWindowFocus()));
            if (focused.get()) break;
            SystemClock.sleep(20);
        } while (SystemClock.uptimeMillis() < focusDeadline);
        assertTrue("Viewer owns input before pager touch", focused.get());
        float[] point = new float[2];
        instrumentation.runOnMainSync(() -> {
            assertTargetFits(view);
            int[] at = new int[2];
            view.getLocationInWindow(at);
            point[0] = at[0] + view.getWidth() / 2f;
            point[1] = at[1] + view.getHeight() - 2 * host.getResources().getDisplayMetrics().density;
        });
        long downTime = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action,
                    point[0], point[1], 0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try { instrumentation.runOnMainSync(() -> assertTrue("Pager touch dispatched", host.dispatchTouchEvent(event))); }
            finally { event.recycle(); }
        }
        instrumentation.waitForIdleSync();
    }

    private void clickViewerAction(String name) {
        instrumentation.runOnMainSync(() -> {
            View action = viewerField(name, View.class);
            assertTrue(name + " enabled", action.isEnabled());
            assertTrue(name + " dispatched", action.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void clickIdHeader() {
        instrumentation.runOnMainSync(() -> {
            TableRow row = (TableRow) viewerField("headerTable", TableLayout.class).getChildAt(0);
            assertTrue("Sort header dispatched", row.getChildAt(1).performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void pollIdSortIndicator(String indicator) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> found = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                TableRow row = (TableRow) viewerField("headerTable", TableLayout.class).getChildAt(0);
                LinearLayout header = (LinearLayout) row.getChildAt(1);
                found.set(((TextView) header.getChildAt(1)).getText().toString().startsWith(indicator));
            });
            if (found.get()) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Sort indicator did not become " + indicator);
    }

    private void pollGridFirstId(String expected, int rowCount) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                TableLayout table = viewerField("dataTable", TableLayout.class);
                if (table.getChildCount() != rowCount || table.isLayoutRequested()) return;
                TableRow first = (TableRow) table.getChildAt(0);
                ready.set(first.isLaidOut() && !first.isLayoutRequested()
                        && expected.contentEquals(((TextView) first.getChildAt(1)).getText()));
            });
            if (ready.get()) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Grid did not show first id " + expected + " with " + rowCount + " rows");
    }

    private void pollNoMatches() throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                TextView empty = viewerField("emptyView", TextView.class);
                ready.set(empty.isShown()
                        && context.getString(R.string.sqlite_no_matches).contentEquals(empty.getText())
                        && viewerField("dataTable", TableLayout.class).getChildCount() == 0);
            });
            if (ready.get()) return;
            Thread.sleep(200);
        }
        throw new AssertionError("No-match message and empty grid did not settle");
    }

    private void selectTab(int index) throws InterruptedException {
        instrumentation.runOnMainSync(() -> {
            TabLayout tabs = find(host.getWindow().getDecorView(), TabLayout.class);
            assertNotNull("Viewer tabs present", tabs);
            assertNotNull("Viewer tab present: " + index, tabs.getTabAt(index));
            tabs.getTabAt(index).select();
        });
        instrumentation.waitForIdleSync();
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                String name = index == 0 ? "dataPage" : index == 1 ? "structureBody" : "infoBody";
                View body = viewerField(name, View.class);
                ready.set(body.isShown() && body.isLaidOut() && !body.isLayoutRequested());
            });
            if (ready.get()) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Selected tab did not lay out: " + index);
    }

    private <T> T viewerField(String name, Class<T> type) {
        try {
            Field field = SqliteViewerActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return type.cast(field.get(host));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void launchFixtureHost() {
        Intent intent = new Intent(context, SqliteViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(SqliteViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteViewerActivity.EXTRA_ENCRYPTED, false);
        host = (SqliteViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    private void closeFixtureHost() {
        if (host != null) {
            final SqliteViewerActivity closing = host;
            if (!closing.isDestroyed()) {
                instrumentation.runOnMainSync(closing::finish);
                long deadline = android.os.SystemClock.uptimeMillis() + 10_000;
                while (!closing.isDestroyed()
                        && android.os.SystemClock.uptimeMillis() < deadline) {
                    android.os.SystemClock.sleep(50);
                }
            }
            instrumentation.waitForIdleSync();
        }
        host = null;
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

    private static void collectTextViews(View view, List<TextView> texts) {
        if (view instanceof TextView text) texts.add(text);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) collectTextViews(group.getChildAt(i), texts);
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

        // Wait for the launched system picker, including a cold process start.
        // Sending Back while its launch is still pending can hit the viewer or
        // the outgoing dialog window instead of cancelling the picker.
        long pickerDeadline = SystemClock.uptimeMillis() + 30_000;
        boolean pickerFocused = false;
        while (SystemClock.uptimeMillis() < pickerDeadline) {
            AccessibilityNodeInfo root = instrumentation.getUiAutomation().getRootInActiveWindow();
            if (root != null) {
                try {
                    CharSequence owner = root.getPackageName();
                    if (owner != null && owner.toString().endsWith(".documentsui")) {
                        pickerFocused = true;
                        break;
                    }
                } finally {
                    root.recycle();
                }
            }
            Thread.sleep(250);
        }
        assertTrue("Export launch reached the focused system document picker", pickerFocused);

        // Back out of the system document picker the export launch opened
        // (key injection into another app is denied; the accessibility
        // global-back action is the cross-app route, cf. §8.116), then the
        // viewer must hold window focus again.
        assertTrue("System Back accepted for the focused picker",
                instrumentation.getUiAutomation().performGlobalAction(
                        android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK));
        long focusDeadline = SystemClock.uptimeMillis() + 15_000;
        boolean focused = false;
        boolean keyboardDismissed = false;
        while (SystemClock.uptimeMillis() < focusDeadline) {
            AtomicReference<Boolean> hasFocus = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> hasFocus.set(host.hasWindowFocus()));
            if (Boolean.TRUE.equals(hasFocus.get())) {
                focused = true;
                break;
            }
            if (!keyboardDismissed && focusDeadline - SystemClock.uptimeMillis() < 13000) {
                AccessibilityNodeInfo root = instrumentation.getUiAutomation().getRootInActiveWindow();
                if (root != null && root.getPackageName() != null
                        && root.getPackageName().toString().endsWith(".documentsui")) {
                    assertTrue("Back cancels the picker after keyboard dismissal",
                            instrumentation.getUiAutomation().performGlobalAction(
                                    android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK));
                    keyboardDismissed = true;
                }
                if (root != null) root.recycle();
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
