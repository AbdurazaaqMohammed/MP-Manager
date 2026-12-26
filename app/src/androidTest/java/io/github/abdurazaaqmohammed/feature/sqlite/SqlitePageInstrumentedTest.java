package io.github.abdurazaaqmohammed.feature.sqlite;

import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * SQLite viewer page chrome and saved-state restoration on a synthetic
 * two-table fixture (aardvark sorts first; items has 105 rows over two pages
 * plus a draft inserted through the real row form). Covers themes/fonts
 * chrome including tab labels, table-picker selection, recreation restoring
 * selected table/tab, page index, search filter, horizontal/vertical scroll
 * and dirty draft rows in the working copy, then saves through the real flow
 * and verifies write-back in the fixture database.
 */
@SdkSuppress(minSdkVersion = 29)
public class SqlitePageInstrumentedTest {

    private static final int ITEM_COUNT = 105;
    private static final String DRAFT_NAME = "draft-name-999-abcdefghijklmnopqrstuv";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SqliteViewerActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private File fixtureDirectory;
    private File fixture;
    private File fontFile;
    private final List<File> ownedFiles = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());

        fixtureDirectory = new File(context.getCacheDir(), "sqlite-page-fixture-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
        fixture = new File(fixtureDirectory, "people.db");
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(fixture, null);
        try {
            db.execSQL("CREATE TABLE aardvark (id INTEGER PRIMARY KEY, name TEXT)");
            db.execSQL("INSERT INTO aardvark VALUES (1, 'aardvark-row')");
            db.execSQL("CREATE TABLE items (id INTEGER PRIMARY KEY, name TEXT, note TEXT, score REAL)");
            db.beginTransaction();
            try {
                for (int i = 1; i <= ITEM_COUNT; i++) {
                    db.execSQL("INSERT INTO items VALUES (" + i + ", '" + nameValue(i)
                            + "', '" + noteValue(i) + "', " + (i + 0.5) + ")");
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } finally {
            db.close();
        }
        assertTrue("SQLite fixture created", fixture.isFile());

        fontFile = new File(fixtureDirectory, "bundled-app-font.ttf");
        ownedFiles.add(fontFile);
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            ThemeRegistry.reload(context);
        });
    }

    @After public void tearDown() throws Exception {
        Throwable failure = null;
        try {
            finishHost();
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (defaultsBefore != null) {
            try {
                restorePreferences(prefs, defaultsBefore);
                restorePreferences(packPrefs, packsBefore);
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
            try {
                instrumentation.runOnMainSync(() -> {
                    ThemePacks.invalidateCachedSnapshot();
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                });
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }
        try {
            deleteTree(fixtureDirectory);
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
        if (failure instanceof Exception exception) throw exception;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new AssertionError("Cleanup failed", failure);
    }

    @Test public void pageChromeAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                awaitAnyLoaded();
                if (!tableButtonText().startsWith("items")) {
                    selectTable("items", theme, customFont, defaultStyles);
                }
                awaitLoaded(1, 2);
                assertPageChrome(theme, customFont, defaultStyles);
                finishHost();
            }
        }
    }

    @Test public void recreationRestoresTableTabPageScrollFilterDraftAndSaveWritesBack() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launch();
        awaitAnyLoaded();
        if (!tableButtonText().startsWith("items")) {
            selectTable("items", null, false, null);
        }
        awaitLoaded(1, 2);

        instrumentation.runOnMainSync(() -> {
            try {
                ((View) field("dataScroll").get(host)).scrollTo(120, 0);
                ((View) field("dataVertical").get(host)).scrollTo(0, 400);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        await("Scroll positions did not apply", () -> scrollField("dataScroll", true) == 120
                && scrollField("headerScroll", true) == 120
                && scrollField("dataVertical", false) == 400);

        insertDraftThroughForm();
        assertEquals("Draft insert marks the store dirty", true, booleanField("dirty"));

        selectTab(1);
        await("Structure tab did not show", () -> intField("activeTab") == 1
                && viewVisibility("structurePage") == View.VISIBLE);
        String expectedSummary = context.getResources().getQuantityString(
                R.plurals.sqlite_structure_summary, 4, 4);
        await("Structure summary did not render", () -> findTextView(expectedSummary) != null);

        int expectedX = scrollField("dataScroll", true);
        int expectedY = scrollField("dataVertical", false);
        recreateAndAdopt();
        await("Restored table selection", () -> tableButtonText().startsWith("items"));
        await("Restored active tab", () -> intField("activeTab") == 1
                && viewVisibility("structurePage") == View.VISIBLE
                && selectedTabPosition() == 1);
        assertEquals("Restored dirty state", true, booleanField("dirty"));

        selectTab(0);
        awaitLoaded(1, 2);
        await("Restored horizontal scroll", () -> scrollField("dataScroll", true) == expectedX
                && scrollField("headerScroll", true) == expectedX);
        await("Restored vertical scroll", () -> scrollField("dataVertical", false) == expectedY);

        clickFieldButton("nextButton");
        awaitLoaded(2, 2);
        awaitRowWithCellText(DRAFT_NAME);

        setSearchText("name-10");
        await("Filtered page did not load", () -> intField("pageIndex") == 0
                && findRowWithCellText(nameValue(100)) != null);
        recreateAndAdopt();
        await("Restored filter text", () -> "name-10".equals(searchText()));
        await("Restored filtered table", () -> tableButtonText().startsWith("items")
                && findRowWithCellText(nameValue(100)) != null);
        assertEquals("Restored dirty state after filter", true, booleanField("dirty"));

        setSearchText("");
        awaitLoaded(1, 2);
        instrumentation.runOnMainSync(() -> {
            try {
                MaterialButton save = (MaterialButton) field("saveButton").get(host);
                assertTrue("Save click handled", save.performClick());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        // SQLite save success reports via toast and clears dirty (no dialog).
        AtomicReference<String> saveDiag = new AtomicReference<>("no state");
        try {
            await("Save did not finish", () -> {
                saveDiag.set("dirty=" + booleanField("dirty") + " busy=" + booleanField("busy"));
                return !booleanField("dirty") && !booleanField("busy");
            });
        } catch (AssertionError timeout) {
            throw new AssertionError("Save did not finish; state: " + saveDiag.get(), timeout);
        }

        String storedName;
        SQLiteDatabase checkDb = SQLiteDatabase.openDatabase(
                fixture.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
        try (Cursor cursor = checkDb.rawQuery("SELECT name FROM items WHERE id = 999", null)) {
            assertTrue("Draft row present in the fixture database", cursor.moveToFirst());
            storedName = cursor.getString(0);
        } finally {
            checkDb.close();
        }
        assertEquals("Draft written back to the fixture database", DRAFT_NAME, storedName);
    }

    // ---------- page chrome ----------

    private void assertPageChrome(String theme, boolean customFont,
                                  Map<String, Integer> defaultStyles) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
                assertEquals("Requested light/dark configuration applied",
                        BuiltInThemes.LIGHT_ID.equals(theme) ? Configuration.UI_MODE_NIGHT_NO
                                : Configuration.UI_MODE_NIGHT_YES,
                        host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
                Typeface selectedFont = AppFont.typeface(host);
                if (customFont) {
                    assertNotNull("Bundled app font loaded", selectedFont);
                } else {
                    assertNull("Default app font has no custom override", selectedFont);
                }
                String prefix = theme + "/";

                TextView title = null;
                TextView subtitle = null;
                ViewGroup toolbar = (ViewGroup) field("toolbar").get(host);
                for (int i = 0; i < toolbar.getChildCount(); i++) {
                    if (toolbar.getChildAt(i) instanceof TextView text) {
                        if ("people.db".contentEquals(text.getText())) title = text;
                        else subtitle = text;
                    }
                }
                assertNotNull("Toolbar title present", title);
                assertNotNull("Toolbar subtitle present", subtitle);
                assertFont(title, prefix + "title", customFont, selectedFont, defaultStyles);
                assertFont(subtitle, prefix + "subtitle", customFont, selectedFont, defaultStyles);

                TabLayout tabLayout = (TabLayout) field("tabLayout").get(host);
                String[] tabTexts = {context.getString(R.string.sqlite_tab_data),
                        context.getString(R.string.sqlite_tab_structure),
                        context.getString(R.string.sqlite_tab_info)};
                for (int t = 0; t < tabTexts.length; t++) {
                    TextView tabText = findTextView(tabTexts[t]);
                    assertNotNull("Tab label present: " + tabTexts[t], tabText);
                    assertFont(tabText, prefix + "tab-" + t, customFont, selectedFont, defaultStyles);
                }
                assertEquals("Data tab selected initially", 0, tabLayout.getSelectedTabPosition());

                MaterialButton tableButton = (MaterialButton) field("tableButton").get(host);
                assertTrue("Table button shows items: " + tableButton.getText(),
                        tableButton.getText().toString().startsWith("items"));
                assertTrue("Table button is at least 48dp high", tableButton.getHeight() >= dp(48));
                assertTrue("Table button minimum height is 48dp", tableButton.getMinimumHeight() >= dp(48));
                assertFont(tableButton, prefix + "table-button", customFont, selectedFont, defaultStyles);

                assertNotNull("Schema button present by description",
                        findByContentDescription(context.getString(R.string.sqlite_schema)));
                assertNotNull("SQL console button present by description",
                        findByContentDescription(context.getString(R.string.sqlite_sql)));
                assertNotNull("Tools button present by description",
                        findByContentDescription(context.getString(R.string.sqlite_tools)));

                TextInputLayout searchLayout = (TextInputLayout) field("searchLayout").get(host);
                assertEquals("Search label preserved", context.getString(R.string.sqlite_search_hint),
                        String.valueOf(searchLayout.getHint()));
                assertEquals("Search field is outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        searchLayout.getBoxBackgroundMode());
                assertFont((TextView) field("searchInput").get(host), prefix + "search",
                        customFont, selectedFont, defaultStyles);

                TextView info = (TextView) field("infoView").get(host);
                assertTrue("Info text reports the row total",
                        info.getText().toString().contains("105"));
                assertFont(info, prefix + "info", customFont, selectedFont, defaultStyles);

                MaterialButton save = (MaterialButton) field("saveButton").get(host);
                if (host.getResources().getConfiguration().screenWidthDp >= 400) {
                    assertEquals("Save button text", context.getString(R.string.save),
                            save.getText().toString());
                    assertFont(save, prefix + "save", customFont, selectedFont, defaultStyles);
                }
                assertFalse("Save disabled before any edit", save.isEnabled());
                assertTrue("Save button is at least 48dp high", save.getHeight() >= dp(48));

                MaterialButton previous = (MaterialButton) field("previousButton").get(host);
                MaterialButton next = (MaterialButton) field("nextButton").get(host);
                MaterialButton add = (MaterialButton) field("addButton").get(host);
                assertEquals("Previous description", context.getString(R.string.previous),
                        String.valueOf(previous.getContentDescription()));
                assertEquals("Next description", context.getString(R.string.next),
                        String.valueOf(next.getContentDescription()));
                assertEquals("Add description", context.getString(R.string.sqlite_add_row),
                        String.valueOf(add.getContentDescription()));
                assertFalse("Previous disabled on page one", previous.isEnabled());
                assertTrue("Next enabled on page one", next.isEnabled());
                assertTrue("Add enabled for an insertable table", add.isEnabled());

                TextView pageView = (TextView) field("pageView").get(host);
                assertEquals("Page readout", context.getString(R.string.sqlite_page_info, 1, 2),
                        pageView.getText().toString());

                View headerTable = (View) field("headerTable").get(host);
                TextView nameHeader = findTextViewIn((ViewGroup) headerTable, "name");
                assertNotNull("Name header present", nameHeader);
                assertEquals("Name header bold", Typeface.BOLD, nameHeader.getTypeface().getStyle());
                assertFont(nameHeader, prefix + "name-header", customFont, selectedFont, defaultStyles);

                View dataTable = (View) field("dataTable").get(host);
                View row = ((ViewGroup) dataTable).getChildAt(0);
                TextView nameCell = findTextViewIn((ViewGroup) row, nameValue(1));
                assertNotNull("First name cell present", nameCell);
                assertEquals("Name cell text style", Typeface.NORMAL, nameCell.getTypeface().getStyle());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void assertFont(TextView text, String role, boolean customFont,
                            Typeface selectedFont, Map<String, Integer> defaultStyles) {
        assertNotNull("Typeface present: " + role, text.getTypeface());
        if (customFont) {
            Integer originalStyle = defaultStyles.get(role);
            assertNotNull("Default-font emphasis captured: " + role, originalStyle);
            assertEquals("Bundled font preserves original emphasis: " + role,
                    originalStyle.intValue(), text.getTypeface().getStyle());
            assertEquals("Chrome uses bundled app font: " + role,
                    Typeface.create(selectedFont, originalStyle), text.getTypeface());
        } else {
            defaultStyles.put(role, text.getTypeface().getStyle());
        }
    }

    // ---------- flows ----------

    private void selectTable(String labelPrefix, String theme, boolean customFont,
                             Map<String, Integer> defaultStyles) throws Exception {
        clickFieldButton("tableButton");
        View picker = requireDialog(context.getString(R.string.sqlite_choose_table));
        if (theme != null) {
            instrumentation.runOnMainSync(() -> {
                TextView title = picker.findViewById(androidx.appcompat.R.id.alertTitle);
                assertEquals("Picker title", context.getString(R.string.sqlite_choose_table),
                        title.getText().toString());
                assertFont(title, theme + "/table-picker/title", customFont,
                        AppFont.typeface(host), defaultStyles);
            });
        }
        clickItemByTextPrefix(picker, labelPrefix);
        await("Table button did not follow selection",
                () -> tableButtonText().startsWith(labelPrefix));
    }

    private void insertDraftThroughForm() throws Exception {
        clickFieldButton("addButton");
        View form = requireDialog(context.getString(R.string.sqlite_add_row));
        instrumentation.runOnMainSync(() -> {
            TextView title = form.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Add row title", context.getString(R.string.sqlite_add_row),
                    title.getText().toString());
            assertNotNull("Add row title font", title.getTypeface());
        });
        List<TextInputEditText> inputs = all(form, TextInputEditText.class);
        assertEquals("One input per column", 4, inputs.size());
        instrumentation.runOnMainSync(() -> {
            inputs.get(0).setText("999");
            inputs.get(1).setText(DRAFT_NAME);
            inputs.get(2).setText("draft note");
            inputs.get(3).setText("9.5");
        });
        clickButton(form, android.R.id.button1);
        await("Draft insert did not finish", () -> !booleanField("busy") && booleanField("dirty"));
    }

    private void selectTab(int index) {
        instrumentation.runOnMainSync(() -> {
            try {
                TabLayout tabLayout = (TabLayout) field("tabLayout").get(host);
                TabLayout.Tab tab = tabLayout.getTabAt(index);
                assertNotNull("Tab present: " + index, tab);
                tab.select();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void recreateAndAdopt() throws Exception {
        AtomicReference<SqliteViewerActivity> recreated = new AtomicReference<>();
        SqliteViewerActivity previous = host;
        Application.ActivityLifecycleCallbacks callback = new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                if (activity instanceof SqliteViewerActivity created && created != previous) {
                    recreated.set(created);
                }
            }
            @Override public void onActivityStarted(Activity activity) { }
            @Override public void onActivityResumed(Activity activity) { }
            @Override public void onActivityPaused(Activity activity) { }
            @Override public void onActivityStopped(Activity activity) { }
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) { }
            @Override public void onActivityDestroyed(Activity activity) { }
        };
        previous.getApplication().registerActivityLifecycleCallbacks(callback);
        try {
            instrumentation.runOnMainSync(previous::recreate);
            await("Recreated host did not appear", () -> recreated.get() != null
                    && !recreated.get().isDestroyed() && recreated.get().hasWindowFocus());
            host = recreated.get();
        } finally {
            previous.getApplication().unregisterActivityLifecycleCallbacks(callback);
        }
    }

    // ---------- harness ----------

    private void configureAppearance(String theme, boolean customFont) throws InterruptedException {
        finishHost();
        SharedPreferences.Editor edit = prefs.edit()
                .putString(ThemeRegistry.PREF_KEY, theme)
                .remove(ThemeRegistry.ACCENT_PREF_KEY)
                .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putString("working_mode", "non_root");
        if (customFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launch() {
        Intent intent = new Intent(context, SqliteViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(SqliteViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteViewerActivity.EXTRA_ENCRYPTED, false);
        host = (SqliteViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    private void finishHost() throws InterruptedException {
        SqliteViewerActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissHostDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("SQLite host did not finish destroying", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void dismissHostDialogs(SqliteViewerActivity closing) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != closing || root == closing.getWindow().peekDecorView()) continue;
            try {
                Field field = root.getClass().getDeclaredField("mWindow");
                field.setAccessible(true);
                if (!(field.get(root) instanceof Window window)) continue;
                Window.Callback callback = window.getCallback();
                while (callback instanceof WindowCallbackWrapper wrapper) callback = wrapper.getWrapped();
                if (callback instanceof Dialog dialog) dialog.dismiss();
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
    }

    private static Activity ownerActivity(View root) {
        Context current = root.getContext();
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    private void awaitAnyLoaded() throws Exception {
        await("Viewer did not load its first page", () -> {
            try {
                TextView pageView = (TextView) field("pageView").get(host);
                return pageView.getText() != null && !pageView.getText().toString().isEmpty()
                        && !booleanField("busy");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void awaitLoaded(int page, int pages) throws Exception {
        String expected = context.getString(R.string.sqlite_page_info, page, pages);
        AtomicReference<String> diag = new AtomicReference<>("no state");
        try {
            await("Viewer did not load page " + page, () -> {
                try {
                    TextView pageView = (TextView) field("pageView").get(host);
                    diag.set("pageView='" + pageView.getText() + "' pageIndex=" + intField("pageIndex")
                            + " busy=" + booleanField("busy") + " table=" + tableButtonText()
                            + " tab=" + intField("activeTab"));
                    return expected.contentEquals(pageView.getText()) && !booleanField("busy");
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
        } catch (AssertionError timeout) {
            throw new AssertionError("Viewer did not load page " + page + "; state: " + diag.get(), timeout);
        }
    }

    private View requireDialog(String title) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        AtomicReference<String> diag = new AtomicReference<>("no windows");
        try {
            await("Dialog did not appear: " + title, () -> {
                View root = findDialog(title);
                if (root == null) {
                    StringBuilder summary = new StringBuilder();
                    for (View windowRoot : WindowInspector.getGlobalWindowViews()) {
                        Activity owner = ownerActivity(windowRoot);
                        TextView alertTitle = windowRoot.findViewById(androidx.appcompat.R.id.alertTitle);
                        summary.append('[')
                                .append(owner == null ? "null" : owner.getClass().getSimpleName())
                                .append(" shown=").append(windowRoot.isShown())
                                .append(" title=").append(alertTitle == null ? "null" : alertTitle.getText())
                                .append(']');
                    }
                    diag.set(summary.toString());
                    return false;
                }
                if (!root.isLaidOut() || root.isLayoutRequested()) return false;
                found.set(root);
                return true;
            });
        } catch (AssertionError timeout) {
            throw new AssertionError("Dialog did not appear: " + title + "; windows: " + diag.get(), timeout);
        }
        return found.get();
    }

    private View findDialog(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || root == host.getWindow().peekDecorView()) continue;
            TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (candidate != null && title.contentEquals(candidate.getText())) return root;
        }
        return null;
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button handled", button.performClick());
        });
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    private void clickItemByTextPrefix(View dialog, String prefix) throws Exception {
        AtomicReference<ListView> found = new AtomicReference<>();
        AtomicReference<Integer> positionRef = new AtomicReference<>();
        await("Dialog item did not appear: " + prefix, () -> {
            for (ListView list : all(dialog, ListView.class)) {
                if (list.getAdapter() == null) continue;
                for (int i = 0; i < list.getAdapter().getCount(); i++) {
                    if (String.valueOf(list.getAdapter().getItem(i)).startsWith(prefix)) {
                        found.set(list);
                        positionRef.set(i);
                        return true;
                    }
                }
            }
            return false;
        });
        int position = positionRef.get();
        await("Dialog item did not lay out: " + prefix, () -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Dialog item click handled",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private View awaitRowWithCellText(String text) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("Row did not lay out: " + text, () -> {
            View row = findRowWithCellText(text);
            if (row == null || !row.isLaidOut() || row.isLayoutRequested() || !row.isShown()) return false;
            found.set(row);
            return true;
        });
        return found.get();
    }

    private View findRowWithCellText(String text) {
        if (Looper.myLooper() == Looper.getMainLooper()) return findRowWithCellTextOnMain(text);
        AtomicReference<View> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(findRowWithCellTextOnMain(text)));
        return ref.get();
    }

    private View findRowWithCellTextOnMain(String text) {
        try {
            View dataTable = (View) field("dataTable").get(host);
            for (int i = 0; i < ((ViewGroup) dataTable).getChildCount(); i++) {
                View row = ((ViewGroup) dataTable).getChildAt(i);
                for (TextView cell : all(row, TextView.class)) {
                    if (text.contentEquals(cell.getText())) return row;
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        return null;
    }

    private void clickFieldButton(String fieldName) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                MaterialButton button = (MaterialButton) field(fieldName).get(host);
                assertTrue("Button click handled: " + fieldName, button.performClick());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private String tableButtonText() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return ((TextView) field("tableButton").get(host)).getText().toString();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<String> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(tableButtonText()));
        return ref.get();
    }

    private void setSearchText(String text) {
        instrumentation.runOnMainSync(() -> {
            try {
                ((TextView) field("searchInput").get(host)).setText(text);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private String searchText() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return ((TextView) field("searchInput").get(host)).getText().toString();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<String> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(searchText()));
        return ref.get();
    }

    private int selectedTabPosition() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return ((TabLayout) field("tabLayout").get(host)).getSelectedTabPosition();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<Integer> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(selectedTabPosition()));
        return ref.get();
    }

    private int viewVisibility(String name) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return ((View) field(name).get(host)).getVisibility();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<Integer> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(viewVisibility(name)));
        return ref.get();
    }

    private int intField(String name) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return field(name).getInt(host);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<Integer> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(intField(name)));
        return ref.get();
    }

    private boolean booleanField(String name) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return field(name).getBoolean(host);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<Boolean> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(booleanField(name)));
        return ref.get();
    }

    private int scrollField(String name, boolean horizontal) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                View scroll = (View) field(name).get(host);
                return horizontal ? scroll.getScrollX() : scroll.getScrollY();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<Integer> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(scrollField(name, horizontal)));
        return ref.get();
    }

    private TextView findTextView(String text) {
        return findTextViewIn(host.getWindow().getDecorView(), text);
    }

    private static TextView findTextViewIn(View root, String text) {
        for (TextView candidate : all(root, TextView.class)) {
            if (text.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }

    private View findByContentDescription(String description) {
        for (View candidate : all(host.getWindow().getDecorView(), View.class)) {
            CharSequence candidateDescription = candidate.getContentDescription();
            if (candidateDescription != null && description.contentEquals(candidateDescription)) {
                return candidate;
            }
        }
        return null;
    }

    private Field field(String name) throws NoSuchFieldException {
        Field field = SqliteViewerActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private void await(String description, BooleanSupplier condition) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean ready = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            Thread.sleep(50);
        }
        throw new AssertionError(description);
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(root, type, out);
        return out;
    }

    private static <T extends View> void collect(View view, Class<T> type, List<T> out) {
        if (type.isInstance(view)) out.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), type, out);
        }
    }

    private static String nameValue(int i) {
        return String.format("name-%03d-abcdefghijklmnopqrstuv", i);
    }

    private static String noteValue(int i) {
        return String.format("note-%03d-abcdefghijklmnopqrstuv", i);
    }

    private static void deleteTree(File root) throws Exception {
        if (root == null || !root.exists()) return;
        try (Stream<java.nio.file.Path> stream = Files.walk(root.toPath())) {
            stream.sorted((a, b) -> b.compareTo(a)).forEach(path -> path.toFile().delete());
        }
    }

    private static Throwable appendFailure(Throwable previous, Throwable next) {
        if (previous == null) return next;
        previous.addSuppressed(next);
        return previous;
    }

    private static void restorePreferences(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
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
        assertTrue("Original preferences restored", edit.commit());
    }
}
