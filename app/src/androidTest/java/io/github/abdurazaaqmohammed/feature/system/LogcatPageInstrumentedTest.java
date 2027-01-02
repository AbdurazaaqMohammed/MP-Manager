package io.github.abdurazaaqmohammed.feature.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.system.LogcatActivity;
import io.github.abdurazaaqmohammed.util.misc.EditorTasks;
import io.github.abdurazaaqmohammed.util.misc.LogcatReader;

/**
 * Exercises LogcatActivity's page chrome: toolbar/banner/search/level-select/
 * controls/empty-view app font across themes, the level exposed select and its
 * filter contract, a synthetic monospace log row and its real long-press popup
 * (filter-by-package and copy), and parked-state snapshot/restore of
 * pause/query/level through the real pending-restore token path. Launching the
 * viewer starts its capture service; each owned launch is stopped during
 * cleanup, and an already-running capture skips this suite. No logs are saved
 * or exported and no shortcut/settings action is invoked.
 */
@SdkSuppress(minSdkVersion = 29)
public class LogcatPageInstrumentedTest {

    private static final int[] LEVEL_RES = {
            R.string.logcat_level_all, R.string.logcat_level_verbose, R.string.logcat_level_debug,
            R.string.logcat_level_info, R.string.logcat_level_warning, R.string.logcat_level_error,
            R.string.logcat_level_fatal, R.string.logcat_level_silent};

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private LogcatActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private SharedPreferences hintPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Map<String, ?> hintsBefore;
    private File fixtureDirectory;
    private File fontFile;
    private final List<File> ownedFiles = new ArrayList<>();
    private boolean ownsCapture;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        AtomicBoolean running = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> running.set(LogcatService.isRunning()));
        Assume.assumeFalse("Leave an existing capture session untouched", running.get());

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        hintPrefs = context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        hintsBefore = new HashMap<>(hintPrefs.getAll());
        assertTrue("Long-press hint already seen", hintPrefs.edit()
                .putBoolean(EditorLongPressHints.prefKey("logcat"), true).commit());
        assertTrue("Non-root capture preferences saved", prefs.edit()
                .putString("working_mode", "non_root")
                .remove(LogcatService.PREF_KEEP_RUNNING)
                .remove(LogcatService.PREF_AUTO_START).commit());

        fixtureDirectory = new File(context.getCacheDir(), "logcat-page-" + UUID.randomUUID());
        assertTrue("Private cache fixture directory created", fixtureDirectory.mkdir());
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
            finishHostAndStopCapture();
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (defaultsBefore != null) {
            try {
                restorePreferences(prefs, defaultsBefore);
                restorePreferences(packPrefs, packsBefore);
                restorePreferences(hintPrefs, hintsBefore);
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
        for (File file : ownedFiles) {
            try {
                if (file.exists() && !file.delete()) {
                    throw new AssertionError("Owned fixture removed: " + file.getName());
                }
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }
        try {
            if (fixtureDirectory != null && fixtureDirectory.exists() && !fixtureDirectory.delete()) {
                throw new AssertionError("Private fixture directory removed");
            }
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
                assertPageChrome(theme, customFont, defaultStyles);
                finishHostAndStopCapture();
            }
        }
    }

    @Test public void levelSelectRowMenuAndParkedRestore() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launch();

        MaterialButton pause = (MaterialButton) activityField("pauseBtn").get(host);
        instrumentation.runOnMainSync(() -> assertTrue("Pause capture updates", pause.performClick()));
        Object synthetic = installSyntheticRow();
        assertSyntheticRow(synthetic);
        assertEntryPopup(synthetic);
        instrumentation.runOnMainSync(() -> assertTrue("Resume capture updates", pause.performClick()));

        // Level exposed select: Info (index 3) -> minLevel 2, real dropdown.
        MaterialAutoCompleteTextView levelInput = levelInput();
        assertEquals("Initial level entry is All levels",
                context.getString(R.string.logcat_level_all), levelInput.getText().toString());
        assertEquals("Initial minLevel", -1, intField("minLevel"));
        choose(levelInput, 3);
        assertEquals("Info selection sets minLevel 2", 2, intField("minLevel"));
        assertEquals("Displayed level follows selection",
                context.getString(R.string.logcat_level_info), levelInput.getText().toString());
        assertVisibleLevelsAtLeast(2);

        // Search narrowing to nothing surfaces the empty view; clearing restores.
        setSearchText("zzz-no-match-token");
        await("Empty view did not appear for a nonsense query", () -> {
            try {
                TextView empty = (TextView) activityField("emptyView").get(host);
                return empty.getVisibility() == View.VISIBLE
                        && ((List<?>) activityField("visible").get(host)).isEmpty();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        setSearchText("");
        choose(levelInput(), 0);
        assertEquals("All-levels selection resets minLevel", -1, intField("minLevel"));

        // Parked snapshot captures pause/query/levelPos.
        setSearchText("abc");
        choose(levelInput(), 4);
        Object parked = createParkedState();
        assertEquals("Parked query", "abc", parkedField(parked, "rawQuery"));
        assertEquals("Parked level position", 4, parkedField(parked, "levelPos"));
        assertEquals("Parked paused", false, parkedField(parked, "paused"));

        finishHostAndStopCapture();
        launchWithParkedState(true, false, "restored-q", 5);
        assertEquals("Restored query text", "restored-q", searchText());
        assertEquals("Restored level entry", context.getString(R.string.logcat_level_error),
                levelInput().getText().toString());
        assertEquals("Restored minLevel", 4, intField("minLevel"));
        MaterialButton pauseBtn = (MaterialButton) activityField("pauseBtn").get(host);
        assertEquals("Restored pause state shows Resume",
                context.getString(R.string.logcat_resume), pauseBtn.getText().toString());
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
                int onVariant = MaterialColors.getColor(host,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
                Typeface selectedFont = AppFont.typeface(host);
                if (customFont) {
                    assertNotNull("Bundled app font loaded", selectedFont);
                    assertFalse("Bundled app font differs from default", Typeface.DEFAULT.equals(selectedFont));
                } else {
                    assertNull("Default app font has no custom override", selectedFont);
                }
                String prefix = theme + "/";

                MaterialToolbar toolbar = (MaterialToolbar) activityField("toolbar").get(host);
                TextView title = null;
                TextView subtitle = null;
                for (int i = 0; i < toolbar.getChildCount(); i++) {
                    if (toolbar.getChildAt(i) instanceof TextView text) {
                        if (context.getString(R.string.sidebar_logcat).contentEquals(text.getText())) title = text;
                        else subtitle = text;
                    }
                }
                assertNotNull("Toolbar title present", title);
                assertNotNull("Toolbar subtitle present", subtitle);
                Method modeSubtitle = LogcatActivity.class.getDeclaredMethod("modeSubtitle");
                modeSubtitle.setAccessible(true);
                assertEquals("Toolbar subtitle is the capture mode",
                        host.getString((Integer) modeSubtitle.invoke(host)), subtitle.getText().toString());
                assertFont(title, prefix + "toolbar-title", customFont, selectedFont, defaultStyles);
                assertFont(subtitle, prefix + "toolbar-subtitle", customFont, selectedFont, defaultStyles);

                TextView banner = (TextView) activityField("banner").get(host);
                assertEquals("Banner uses the theme variant color", onVariant, banner.getCurrentTextColor());
                assertFont(banner, prefix + "banner", customFont, selectedFont, defaultStyles);

                TextView search = (TextView) activityField("searchBox").get(host);
                assertEquals("Search hint preserved", context.getString(R.string.logcat_search_hint),
                        String.valueOf(search.getHint()));
                assertFont(search, prefix + "search", customFont, selectedFont, defaultStyles);

                TextInputLayout levelFieldLayout = (TextInputLayout) activityField("levelField").get(host);
                assertNotNull("Level exposed select present", levelFieldLayout);
                assertTrue("Level field meets the 48dp target height", levelFieldLayout.getHeight() >= dp(48));
                TextView levelText = levelFieldLayout.getEditText();
                assertEquals("Initial level entry", context.getString(R.string.logcat_level_all),
                        levelText.getText().toString());
                assertFont(levelText, prefix + "level", customFont, selectedFont, defaultStyles);

                assertControlButton((MaterialButton) activityField("pauseBtn").get(host),
                        context.getString(R.string.logcat_pause), prefix + "pause", customFont, selectedFont, defaultStyles);
                for (MaterialButton button : all(host.getWindow().getDecorView(), MaterialButton.class)) {
                    String text = String.valueOf(button.getText());
                    if (context.getString(R.string.logcat_clear).equals(text)) {
                        assertControlButton(button, text, prefix + "clear", customFont, selectedFont, defaultStyles);
                    } else if (context.getString(R.string.logcat_save).equals(text)) {
                        assertControlButton(button, text, prefix + "save", customFont, selectedFont, defaultStyles);
                    }
                }

                TextView empty = (TextView) activityField("emptyView").get(host);
                assertEquals("Empty text preserved", context.getString(R.string.logcat_empty),
                        empty.getText().toString());
                assertEquals("Empty view uses the theme variant color", onVariant, empty.getCurrentTextColor());
                assertFont(empty, prefix + "empty", customFont, selectedFont, defaultStyles);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void assertControlButton(MaterialButton button, String expectedText, String role,
                                     boolean customFont, Typeface selectedFont,
                                     Map<String, Integer> defaultStyles) {
        assertEquals("Control text preserved: " + role, expectedText, button.getText().toString());
        assertTrue("Control meets the 48dp target height: " + role, button.getHeight() >= dp(48));
        assertTrue("Control minimum height is 48dp: " + role, button.getMinimumHeight() >= dp(48));
        assertFont(button, role, customFont, selectedFont, defaultStyles);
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

    // ---------- synthetic row + popup ----------

    private Object installSyntheticRow() throws Exception {
        Class<?> lineClass = LogcatReader.LogLine.class;
        Constructor<?> constructor = lineClass.getDeclaredConstructor(long.class, long.class,
                String.class, String.class, String.class, String.class, char.class,
                String.class, String.class);
        constructor.setAccessible(true);
        Object line = constructor.newInstance(999_999L, 1_700_000_000_000L, "10234", "4242", "4243",
                "com.example.synthetic", 'W', "SynTag", "synthetic content");
        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked") List<Object> visible =
                        (List<Object>) activityField("visible").get(host);
                visible.add(0, line);
                RecyclerView.Adapter<?> adapter =
                        (RecyclerView.Adapter<?>) activityField("adapter").get(host);
                adapter.notifyDataSetChanged();
                RecyclerView list = (RecyclerView) activityField("list").get(host);
                list.scrollToPosition(0);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        return line;
    }

    private static View findSyntheticRow(RecyclerView list) {
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            for (TextView text : all(row, TextView.class)) {
                if ("synthetic content".contentEquals(text.getText())) return row;
            }
        }
        return null;
    }

    private void assertSyntheticRow(Object line) throws Exception {
        RecyclerView list = (RecyclerView) activityField("list").get(host);
        await("Synthetic row did not lay out", () -> {
            View row = findSyntheticRow(list);
            return row != null && row.isLaidOut() && !row.isLayoutRequested() && row.isShown();
        });
        instrumentation.runOnMainSync(() -> {
            View row = findSyntheticRow(list);
            assertNotNull("Synthetic row present", row);
            LinearLayout box = (LinearLayout) row;
            LinearLayout head = (LinearLayout) box.getChildAt(0);
            TextView time = (TextView) head.getChildAt(0);
            TextView level = (TextView) head.getChildAt(1);
            TextView tag = (TextView) head.getChildAt(2);
            TextView content = (TextView) box.getChildAt(1);
            String expectedTime = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
                    .format(new Date(1_700_000_000_000L));
            assertEquals("Row time text", expectedTime, time.getText().toString());
            assertEquals("Row level text", "W", level.getText().toString());
            assertEquals("Row level color is the W level color", 0xFFFFA000, level.getCurrentTextColor());
            assertEquals("Row tag text", "SynTag", tag.getText().toString());
            assertEquals("Row tag color is primary",
                    MaterialColors.getColor(host, android.R.attr.colorPrimary, Color.BLUE),
                    tag.getCurrentTextColor());
            assertEquals("Row content text", "synthetic content", content.getText().toString());
            assertEquals("Row content color is on-surface",
                    MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                    content.getCurrentTextColor());
            assertEquals("Time keeps normal style", Typeface.NORMAL, time.getTypeface().getStyle());
            assertEquals("Level keeps bold style", Typeface.BOLD, level.getTypeface().getStyle());
            assertEquals("Tag keeps bold style", Typeface.BOLD, tag.getTypeface().getStyle());
            assertEquals("Content keeps normal style", Typeface.NORMAL, content.getTypeface().getStyle());
        });
    }

    private void assertEntryPopup(Object line) throws Exception {
        String[] expectedItems = {
                context.getString(R.string.logcat_filter_package, "com.example.synthetic"),
                context.getString(R.string.logcat_filter_tag, "SynTag"),
                context.getString(R.string.logcat_filter_uid, "10234"),
                context.getString(R.string.logcat_filter_pid, "4242"),
                context.getString(R.string.logcat_copy)};
        openEntryPopup();
        assertPopupItems(expectedItems);
        clickPopupItem(expectedItems, 0);
        await("Popup did not dismiss after filter selection", () -> findPopup(expectedItems) == null);
        assertEquals("Filter-by-package sets the search text", "com.example.synthetic", searchText());

        setSearchText("");
        // Clearing the search rebuilds the list from the service snapshot, so
        // reinstall the synthetic row before reopening its menu.
        installSyntheticRow();
        openEntryPopup();
        clickPopupItem(expectedItems, 4);
        await("Popup did not dismiss after copy", () -> findPopup(expectedItems) == null);
        String expectedCopy = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
                        .format(new Date(1_700_000_000_000L))
                + " W/com.example.synthetic 4242 4243 SynTag: synthetic content";
        instrumentation.runOnMainSync(() -> {
            ClipboardManager clipboard = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            assertNotNull("Clipboard present", clipboard);
            ClipData clip = clipboard.getPrimaryClip();
            assertNotNull("Log line copied", clip);
            assertEquals("Clipboard contains the formatted log line", expectedCopy,
                    clip.getItemAt(0).getText().toString());
        });
    }

    private void openEntryPopup() throws Exception {
        RecyclerView list = (RecyclerView) activityField("list").get(host);
        await("Row did not lay out for long press", () -> {
            View row = findSyntheticRow(list);
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            View row = findSyntheticRow(list);
            assertNotNull("Synthetic row present for long press", row);
            assertTrue("Row long-press opens the entry menu", row.performLongClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertPopupItems(String[] expectedItems) throws Exception {
        AtomicReference<String> diag = new AtomicReference<>("no windows");
        try {
            await("Entry popup did not appear", () -> {
                View popup = findPopup(expectedItems);
                if (popup != null) return true;
                StringBuilder summary = new StringBuilder();
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    Activity owner = ownerActivity(root);
                    summary.append('[')
                            .append(owner == null ? "null" : owner.getClass().getSimpleName())
                            .append(" shown=").append(root.isShown()).append(' ');
                    int shown = 0;
                    for (TextView text : all(root, TextView.class)) {
                        if (shown++ >= 6) break;
                        summary.append('"').append(text.getText()).append("\" ");
                    }
                    summary.append(']');
                }
                diag.set(summary.toString());
                return false;
            });
        } catch (AssertionError timeout) {
            throw new AssertionError("Entry popup did not appear; windows: " + diag.get(), timeout);
        }
        instrumentation.runOnMainSync(() -> {
            ListView list = findPopupList(expectedItems);
            assertNotNull("Popup list present", list);
            assertEquals("Exact popup item count", expectedItems.length, list.getAdapter().getCount());
            List<String> found = new ArrayList<>();
            for (TextView text : all(findPopup(expectedItems), TextView.class)) {
                for (String expected : expectedItems) {
                    if (expected.contentEquals(text.getText())) found.add(expected);
                }
            }
            assertEquals("All popup items rendered exactly once", expectedItems.length, found.size());
        });
    }

    private void clickPopupItem(String[] expectedItems, int position) throws Exception {
        await("Popup item did not lay out", () -> {
            ListView list = findPopupList(expectedItems);
            if (list == null) return false;
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = findPopupList(expectedItems);
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Popup item click handled",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private View findPopup(String[] expectedItems) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || root == host.getWindow().peekDecorView() || !root.isShown()) continue;
            if (findPopupListIn(root, expectedItems) != null) return root;
        }
        return null;
    }

    private ListView findPopupList(String[] expectedItems) {
        View popup = findPopup(expectedItems);
        return popup == null ? null : findPopupListIn(popup, expectedItems);
    }

    private ListView findPopupListIn(View root, String[] expectedItems) {
        for (ListView list : all(root, ListView.class)) {
            if (list.getAdapter() == null || list.getAdapter().getCount() != expectedItems.length) continue;
            // Menu rows may carry blank auxiliary text views; require every
            // expected item text to be present instead.
            List<TextView> texts = all(list, TextView.class);
            boolean matches = true;
            for (String expected : expectedItems) {
                boolean any = false;
                for (TextView text : texts) any |= expected.contentEquals(text.getText());
                matches &= any;
            }
            if (matches) return list;
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context current = root.getContext();
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    // ---------- level select / parked ----------

    private MaterialAutoCompleteTextView levelInput() throws Exception {
        AtomicReference<MaterialAutoCompleteTextView> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                TextInputLayout field = (TextInputLayout) activityField("levelField").get(host);
                ref.set((MaterialAutoCompleteTextView) field.getEditText());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        assertNotNull("Level input present", ref.get());
        return ref.get();
    }

    private String[] levelLabels() {
        String[] labels = new String[LEVEL_RES.length];
        for (int i = 0; i < LEVEL_RES.length; i++) labels[i] = context.getString(LEVEL_RES[i]);
        return labels;
    }

    /** Uses the real exposed-dropdown window and a laid-out option, including on reopen. */
    private void choose(MaterialAutoCompleteTextView input, int position) throws Exception {
        String[] entries = levelLabels();
        instrumentation.runOnMainSync(() -> {
            input.requestFocus();
            input.requestRectangleOnScreen(new Rect(0, 0, input.getWidth(), input.getHeight()), true);
            assertTrue("Level dropdown opens", input.performClick());
        });
        AtomicReference<ListView> found = new AtomicReference<>();
        await("Level dropdown did not appear", () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                for (ListView list : all(root, ListView.class)) {
                    if (!list.isShown() || list.getAdapter() == null || list.getAdapter().getCount() != entries.length) continue;
                    boolean matches = true;
                    for (int i = 0; i < entries.length; i++) matches &= entries[i].equals(list.getAdapter().getItem(i).toString());
                    if (matches) {
                        found.set(list);
                        return true;
                    }
                }
            }
            return false;
        });
        instrumentation.runOnMainSync(() -> found.get().setSelection(position));
        await("Level option did not lay out", () -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Level option selected",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
            assertEquals("Displayed selection follows choice", entries[position], input.getText().toString());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertVisibleLevelsAtLeast(int minLevel) {
        instrumentation.runOnMainSync(() -> {
            try {
                for (Object line : (List<?>) activityField("visible").get(host)) {
                    Method levelIndex = line.getClass().getMethod("levelIndex");
                    assertTrue("Visible lines respect the minimum level",
                            ((Integer) levelIndex.invoke(line)) >= minLevel);
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private Object createParkedState() throws Exception {
        AtomicReference<Object> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                Method create = LogcatActivity.class.getDeclaredMethod("createParkedStateForMinimize");
                create.setAccessible(true);
                ref.set(create.invoke(host));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        assertNotNull("Parked state created", ref.get());
        return ref.get();
    }

    private static Object parkedField(Object parked, String name) throws Exception {
        Field field = parked.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(parked);
    }

    private void launchWithParkedState(boolean paused, boolean autoScroll, String query, int levelPos)
            throws Exception {
        Class<?> stateClass = Class.forName(LogcatActivity.class.getName() + "$ParkedLogcatState");
        Constructor<?> constructor = stateClass.getDeclaredConstructor(
                boolean.class, boolean.class, String.class, int.class, int.class);
        constructor.setAccessible(true);
        Object state = constructor.newInstance(paused, autoScroll, query, levelPos, 0);
        String token = "logcat-page-test-" + UUID.randomUUID();
        Field pending = MinimizedEditors.class.getDeclaredField("PENDING_RESTORE");
        pending.setAccessible(true);
        @SuppressWarnings("unchecked") Map<String, Object> pendingMap =
                (Map<String, Object>) pending.get(null);
        synchronized (pendingMap) {
            pendingMap.put(token, state);
        }
        Intent intent = new Intent(context, LogcatActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(EditorTasks.EXTRA_MINIMIZE_TOKEN, token);
        ownsCapture = true;
        host = (LogcatActivity) instrumentation.startActivitySync(intent);
        await("Restored host did not become foreground",
                () -> !host.isDestroyed() && host.hasWindowFocus());
        instrumentation.waitForIdleSync();
    }

    // ---------- harness ----------

    private void configureAppearance(String theme, boolean customFont) throws InterruptedException {
        finishHostAndStopCapture();
        SharedPreferences.Editor edit = prefs.edit()
                .putString(ThemeRegistry.PREF_KEY, theme)
                .remove(ThemeRegistry.ACCENT_PREF_KEY)
                .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                .putString("working_mode", "non_root");
        if (customFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launch() throws InterruptedException {
        ownsCapture = true;
        host = (LogcatActivity) instrumentation.startActivitySync(new Intent(context, LogcatActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("Viewer ready with its own capture", () -> {
            MaterialToolbar toolbar = first(host.getWindow().getDecorView(), MaterialToolbar.class);
            return host.hasWindowFocus()
                    && host.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)
                    && LogcatService.isRunning() && toolbar != null && toolbar.getMenu().findItem(2) != null;
        });
        instrumentation.runOnMainSync(() -> assertEquals("Capture stays restricted to this app",
                LogcatReader.Mode.OWN_APP, LogcatService.mode()));
    }

    private void finishHostAndStopCapture() throws InterruptedException {
        try {
            if (host != null) {
                LogcatActivity closing = host;
                instrumentation.runOnMainSync(() -> {
                    if (!closing.isDestroyed()) closing.finishAndRemoveTask();
                });
                await("Logcat task destroyed", closing::isDestroyed);
                host = null;
            }
        } finally {
            if (ownsCapture) {
                instrumentation.runOnMainSync(() -> LogcatService.stop(context));
                await("Owned capture service stopped", () -> !LogcatService.isRunning());
                instrumentation.waitForIdleSync();
                ownsCapture = false;
            }
        }
    }

    private void setSearchText(String text) throws InterruptedException {
        instrumentation.runOnMainSync(() -> {
            try {
                TextView search = (TextView) activityField("searchBox").get(host);
                search.setText(text);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        // The search watcher debounces applyFilters by 250ms.
        Thread.sleep(450);
        instrumentation.waitForIdleSync();
    }

    private String searchText() throws Exception {
        AtomicReference<String> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                TextView search = (TextView) activityField("searchBox").get(host);
                ref.set(search.getText().toString());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        return ref.get();
    }

    private int intField(String name) throws Exception {
        AtomicReference<Integer> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                ref.set(activityField(name).getInt(host));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        return ref.get();
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private void await(String description, BooleanSupplier condition) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean ready = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            Thread.sleep(50);
        }
        throw new AssertionError(description);
    }

    private static Field activityField(String name) throws NoSuchFieldException {
        Field field = LogcatActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static <T extends View> T first(View root, Class<T> type) {
        List<T> all = all(root, type);
        return all.isEmpty() ? null : all.get(0);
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
