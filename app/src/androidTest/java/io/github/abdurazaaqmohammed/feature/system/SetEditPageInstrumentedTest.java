package io.github.abdurazaaqmohammed.feature.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.appcompat.widget.Toolbar;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity;
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity.SettingEntry;
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity.SettingType;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity;

/**
 * Exercises SetEditActivity's page chrome only, with synthetic entries installed
 * after the real page load finishes: toolbar/search/chips/overview header fonts
 * across themes, clear-search target and label, overview-card focusability,
 * chip/card filter contracts, and entry-row descriptions with intentional
 * monospace key/value data. No settings are written, deleted or granted; no
 * edit/add dialog is opened.
 */
@SdkSuppress(minSdkVersion = 29)
public class SetEditPageInstrumentedTest {

    private static final String WARNED = "pref_warned_setedit_danger";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SetEditActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private SharedPreferences favoritePrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Map<String, ?> favoritesBefore;
    private File fixtureDirectory;
    private File fontFile;
    private final List<File> ownedFiles = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        favoritePrefs = context.getSharedPreferences("setedit_prefs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        favoritesBefore = new HashMap<>(favoritePrefs.getAll());

        fixtureDirectory = new File(context.getCacheDir(), "setedit-page-" + UUID.randomUUID());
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
            finishHost();
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (defaultsBefore != null) {
            try {
                restorePreferences(prefs, defaultsBefore);
                restorePreferences(packPrefs, packsBefore);
                restorePreferences(favoritePrefs, favoritesBefore);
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

    @Test public void pageChromeSearchAndFiltersAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launchHost();
                waitForPageRead();
                installSyntheticEntries();
                assertPageChrome(theme, customFont, defaultStyles);
                assertGlobalRow(theme, customFont, defaultStyles);
                assertSearchAndClear();
                assertSecureFilterAndRow(theme, customFont, defaultStyles);
                assertCardAndChipFilters();
                finishHost();
            }
        }
    }

    // ---------- contracts ----------

    private void assertPageChrome(String theme, boolean customFont,
                                  Map<String, Integer> defaultStyles) {
        instrumentation.runOnMainSync(() -> {
                assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
                assertEquals("Requested light/dark configuration applied",
                        BuiltInThemes.LIGHT_ID.equals(theme) ? Configuration.UI_MODE_NIGHT_NO
                                : Configuration.UI_MODE_NIGHT_YES,
                        host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
                Typeface selectedFont = AppFont.typeface(host);
                if (customFont) {
                    assertNotNull("Bundled app font loaded", selectedFont);
                    assertFalse("Bundled app font differs from default", Typeface.DEFAULT.equals(selectedFont));
                } else {
                    assertNull("Default app font has no custom override", selectedFont);
                }
                String prefix = theme + "/";

                Toolbar toolbar = host.findViewById(R.id.toolbar);
                assertNotNull("Toolbar present", toolbar);
                TextView title = null;
                for (int i = 0; i < toolbar.getChildCount(); i++) {
                    if (toolbar.getChildAt(i) instanceof TextView text
                            && host.getString(R.string.settings_editor_title).contentEquals(text.getText())) {
                        title = text;
                    }
                }
                assertNotNull("Toolbar title present", title);
                assertFont(title, prefix + "toolbar-title", customFont, selectedFont, defaultStyles);

                TextView favoritesCount = host.findViewById(R.id.tvToolbarFavoritesCount);
                assertNotNull("Toolbar favorites count present", favoritesCount);
                assertEquals("One synthetic favorite", "1", favoritesCount.getText().toString());
                assertEquals("Favorites count is bold", Typeface.BOLD, favoritesCount.getTypeface().getStyle());
                assertFont(favoritesCount, prefix + "fav-count", customFont, selectedFont, defaultStyles);
                assertTrue("Toolbar favorites button is focusable",
                        host.findViewById(R.id.btnToolbarFavorites).isFocusable());

                TextView search = host.findViewById(R.id.etSearch);
                assertEquals("Search hint preserved", host.getString(R.string.search_key_or_value),
                        String.valueOf(search.getHint()));
                assertFont(search, prefix + "search", customFont, selectedFont, defaultStyles);

                assertChip(host.findViewById(R.id.chipAll),
                        host.getString(R.string.all) + " 3", prefix + "chip-all", customFont, selectedFont, defaultStyles);
                assertChip(host.findViewById(R.id.chipGlobal),
                        "Global 1", prefix + "chip-global", customFont, selectedFont, defaultStyles);
                assertChip(host.findViewById(R.id.chipSecure),
                        "Secure 1", prefix + "chip-secure", customFont, selectedFont, defaultStyles);
                assertChip(host.findViewById(R.id.chipSystem),
                        "System 1", prefix + "chip-system", customFont, selectedFont, defaultStyles);
                assertChip(host.findViewById(R.id.chipProps),
                        "Props 0", prefix + "chip-props", customFont, selectedFont, defaultStyles);
                assertChip(host.findViewById(R.id.chipFavorites),
                        host.getString(R.string.favorites) + " 1", prefix + "chip-favorites", customFont, selectedFont, defaultStyles);

                TextView overview = findTextView(host.getString(R.string.overview));
                assertNotNull("Overview heading present", overview);
                assertEquals("Overview heading is bold", Typeface.BOLD, overview.getTypeface().getStyle());
                assertFont(overview, prefix + "overview", customFont, selectedFont, defaultStyles);

                TextView countGlobal = host.findViewById(R.id.tvCountGlobal);
                assertEquals("Global count text", host.getString(R.string.entries_count, 1),
                        countGlobal.getText().toString());
                assertFont(countGlobal, prefix + "count-global", customFont, selectedFont, defaultStyles);

                for (int cardId : new int[]{R.id.cardGlobal, R.id.cardSecure, R.id.cardSystem, R.id.cardProps}) {
                    View card = host.findViewById(cardId);
                    assertNotNull("Overview card present: " + cardId, card);
                    assertTrue("Overview card is focusable: " + cardId, card.isFocusable());
                }

                TextView empty = host.findViewById(R.id.tvEmpty);
                assertFont(empty, prefix + "empty", customFont, selectedFont, defaultStyles);
                assertEquals("Empty view uses the variant color",
                        MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurfaceVariant, 0),
                        empty.getCurrentTextColor());

                FloatingActionButton fab = host.findViewById(R.id.fabAdd);
                assertEquals("FAB accessible label", host.getString(R.string.add_setting),
                        String.valueOf(fab.getContentDescription()));
        });
    }

    private void assertChip(Chip chip, String expectedText, String role, boolean customFont,
                            Typeface selectedFont, Map<String, Integer> defaultStyles) {
        assertNotNull("Chip present: " + role, chip);
        assertEquals("Exact chip text: " + role, expectedText, chip.getText().toString());
        assertFont(chip, role, customFont, selectedFont, defaultStyles);
    }

    private void assertGlobalRow(String theme, boolean customFont,
                                 Map<String, Integer> defaultStyles) throws Exception {
        View row = awaitRow("synthetic_global_key");
        instrumentation.runOnMainSync(() -> {
            TextView key = row.findViewById(R.id.tvKey);
            TextView value = row.findViewById(R.id.tvValue);
            TextView badge = row.findViewById(R.id.tvBadge);
            assertEquals("Row key text", "synthetic_global_key", key.getText().toString());
            assertEquals("Key stays bold monospace data", Typeface.BOLD, key.getTypeface().getStyle());
            assertEquals("Row value text", "global value", value.getText().toString());
            assertEquals("Value keeps normal style", Typeface.NORMAL, value.getTypeface().getStyle());
            assertEquals("Value alpha", 1.0f, value.getAlpha(), 0.001f);
            assertEquals("Badge text", SettingType.GLOBAL.displayName, badge.getText().toString());
            assertEquals("Badge is bold", Typeface.BOLD, badge.getTypeface().getStyle());
            Typeface selectedFont = AppFont.typeface(host);
            assertFont(badge, theme + "/row-badge-global", customFont, selectedFont, defaultStyles);
            if (customFont) {
                assertFalse("Monospace key does not use the app font",
                        Typeface.create(selectedFont, Typeface.BOLD).equals(key.getTypeface()));
            }
            assertTrue("Row is focusable", row.isFocusable());
            assertTrue("Row meets the 48dp target height", row.getHeight() >= dp(48));
            assertEquals("Row accessible description includes favorite state",
                    "synthetic_global_key, global value, " + SettingType.GLOBAL.displayName
                            + ", " + host.getString(R.string.favorites),
                    String.valueOf(row.getContentDescription()));
            assertEquals("Favorite icon shown for the favorite row", View.VISIBLE,
                    row.findViewById(R.id.ivFavorite).getVisibility());
        });
    }

    private void assertSearchAndClear() throws Exception {
        View clearButton = host.findViewById(R.id.btnClearSearch);
        instrumentation.runOnMainSync(() -> {
            TextView search = host.findViewById(R.id.etSearch);
            search.setText("zzz-no-match-token");
        });
        await("Empty view did not appear for a nonsense query", () -> {
            TextView empty = host.findViewById(R.id.tvEmpty);
            return empty.getVisibility() == View.VISIBLE
                    && clearButton.getVisibility() == View.VISIBLE
                    && displayedCount() == 0;
        });
        instrumentation.runOnMainSync(() -> {
            assertTrue("Clear button is at least 48dp wide", clearButton.getWidth() >= dp(48));
            assertTrue("Clear button is at least 48dp high", clearButton.getHeight() >= dp(48));
            assertTrue("Clear button is focusable", clearButton.isFocusable());
            assertEquals("Clear button accessible label",
                    context.getString(R.string.clear_search_results),
                    String.valueOf(clearButton.getContentDescription()));
            AccessibilityNodeInfo node = clearButton.createAccessibilityNodeInfo();
            try {
                assertTrue("Clear button is exposed to accessibility", node.isVisibleToUser());
                assertTrue("Clear button is accessibility-clickable", node.isClickable());
                assertEquals("Clear button accessible text",
                        context.getString(R.string.clear_search_results),
                        node.getContentDescription() == null ? null : node.getContentDescription().toString());
            } finally {
                node.recycle();
            }
        });
        instrumentation.runOnMainSync(() -> assertTrue("Clear button click handled", clearButton.performClick()));
        instrumentation.waitForIdleSync();
        await("Clearing the search did not restore the list", () -> displayedCount() == 3
                && host.findViewById(R.id.btnClearSearch).getVisibility() == View.GONE
                && host.findViewById(R.id.tvEmpty).getVisibility() == View.GONE);
        assertEquals("Search text cleared", "", searchText());
    }

    private void assertSecureFilterAndRow(String theme, boolean customFont,
                                          Map<String, Integer> defaultStyles) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View card = host.findViewById(R.id.cardSecure);
            assertNotNull("Secure overview card present", card);
            assertTrue("Secure card click handled", card.performClick());
        });
        instrumentation.waitForIdleSync();
        await("Secure filter did not apply", () -> SettingType.SECURE.equals(currentFilter())
                && displayedCount() == 1);
        View row = awaitRow("synthetic_secure_key");
        instrumentation.runOnMainSync(() -> {
            TextView value = row.findViewById(R.id.tvValue);
            TextView badge = row.findViewById(R.id.tvBadge);
            assertEquals("Empty value placeholder", "(empty)", value.getText().toString());
            assertEquals("Empty value is italic", Typeface.ITALIC, value.getTypeface().getStyle());
            assertEquals("Empty value alpha", 0.5f, value.getAlpha(), 0.001f);
            assertEquals("Secure badge text", SettingType.SECURE.displayName, badge.getText().toString());
            assertFont(badge, theme + "/row-badge-secure", customFont,
                    AppFont.typeface(host), defaultStyles);
            assertEquals("Secure row accessible description",
                    "synthetic_secure_key, (empty), " + SettingType.SECURE.displayName,
                    String.valueOf(row.getContentDescription()));
            assertEquals("Favorite icon hidden for non-favorite row", View.GONE,
                    row.findViewById(R.id.ivFavorite).getVisibility());
        });
    }

    private void assertCardAndChipFilters() throws Exception {
        instrumentation.runOnMainSync(() -> {
            Chip chipAll = host.findViewById(R.id.chipAll);
            chipAll.setChecked(true);
        });
        instrumentation.waitForIdleSync();
        await("All filter did not restore", () -> currentFilter() == null && displayedCount() == 3);

        instrumentation.runOnMainSync(() -> {
            View card = host.findViewById(R.id.cardGlobal);
            assertNotNull("Global overview card present", card);
            assertTrue("Global card click handled", card.performClick());
        });
        instrumentation.waitForIdleSync();
        await("Global card filter did not apply", () -> SettingType.GLOBAL.equals(currentFilter())
                && displayedCount() == 1);
        instrumentation.runOnMainSync(() -> {
            Chip chipGlobal = host.findViewById(R.id.chipGlobal);
            assertTrue("Global chip checked by its overview card", chipGlobal.isChecked());
        });
    }

    // ---------- synthetic entries ----------

    private void installSyntheticEntries() throws Exception {
        SettingEntry global = new SettingEntry(SettingType.GLOBAL, "synthetic_global_key", "global value");
        SettingEntry secure = new SettingEntry(SettingType.SECURE, "synthetic_secure_key", "");
        SettingEntry system = new SettingEntry(SettingType.SYSTEM, "synthetic_system_key", "system value");
        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked") List<SettingEntry> all =
                        (List<SettingEntry>) activityField("allEntries").get(host);
                all.clear();
                all.add(global);
                all.add(secure);
                all.add(system);
                @SuppressWarnings("unchecked") Map<SettingType, List<SettingEntry>> byType =
                        (Map<SettingType, List<SettingEntry>>) activityField("entriesByType").get(host);
                byType.clear();
                byType.put(SettingType.GLOBAL, new ArrayList<>(List.of(global)));
                byType.put(SettingType.SECURE, new ArrayList<>(List.of(secure)));
                byType.put(SettingType.SYSTEM, new ArrayList<>(List.of(system)));
                byType.put(SettingType.PROP, new ArrayList<>());
                @SuppressWarnings("unchecked") Set<String> favorites =
                        (Set<String>) activityField("favoriteKeys").get(host);
                favorites.clear();
                favorites.add("global:synthetic_global_key");
                invokePrivate("saveFavorites");
                invokePrivate("updateCounts");
                invokePrivate("applyFilter");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        await("Synthetic rows did not lay out", () -> findRow("synthetic_global_key") != null);
    }

    private View awaitRow(String key) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("Row did not lay out: " + key, () -> {
            View row = findRow(key);
            if (row == null || !row.isLaidOut() || row.isLayoutRequested() || !row.isShown()) return false;
            found.set(row);
            return true;
        });
        return found.get();
    }

    private View findRow(String key) {
        RecyclerView list = host.findViewById(R.id.rvEntries);
        if (list == null) return null;
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            TextView keyView = row.findViewById(R.id.tvKey);
            if (keyView != null && key.contentEquals(keyView.getText())) return row;
        }
        return null;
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
                .putString("working_mode", "non_root")
                .putBoolean(WARNED, true);
        if (customFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launchHost() {
        host = (SetEditActivity) instrumentation.startActivitySync(new Intent(context, SetEditActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void finishHost() throws InterruptedException {
        SetEditActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissHostDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("SetEdit host did not finish destroying", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void dismissHostDialogs(SetEditActivity closing) {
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

    private void waitForPageRead() throws InterruptedException {
        try {
            await("Read-only page load did not finish", 45_000,
                    () -> host.findViewById(R.id.progressBar).getVisibility() != View.VISIBLE
                            && host.hasWindowFocus());
        } catch (AssertionError timeout) {
            AtomicReference<String> state = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> state.set("progress="
                    + host.findViewById(R.id.progressBar).getVisibility()
                    + ", focus=" + host.hasWindowFocus()
                    + ", finishing=" + host.isFinishing()
                    + ", destroyed=" + host.isDestroyed()));
            throw new AssertionError("Read-only page load timed out after 45s: " + state.get(), timeout);
        }
    }

    private void await(String description, BooleanSupplier condition) throws InterruptedException {
        await(description, 15_000, condition);
    }

    private void await(String description, long timeoutMs, BooleanSupplier condition) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean ready = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            Thread.sleep(50);
        }
        throw new AssertionError(description);
    }

    private void invokePrivate(String name) {
        try {
            Method method = SetEditActivity.class.getDeclaredMethod(name);
            method.setAccessible(true);
            method.invoke(host);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot invoke " + name, e);
        }
    }

    private static Field activityField(String name) throws NoSuchFieldException {
        Field field = SetEditActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private int displayedCount() {
        // Await conditions already run on the main thread; do not nest runOnMainSync.
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return ((List<?>) activityField("displayedEntries").get(host)).size();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<Integer> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(displayedCount()));
        return ref.get();
    }

    private Object currentFilter() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return activityField("currentFilter").get(host);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<Object> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(currentFilter()));
        return ref.get();
    }

    private String searchText() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            TextView search = host.findViewById(R.id.etSearch);
            return search.getText().toString();
        }
        AtomicReference<String> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(searchText()));
        return ref.get();
    }

    private TextView findTextView(String text) {
        for (TextView candidate : all(host.getWindow().getDecorView(), TextView.class)) {
            if (text.contentEquals(candidate.getText())) return candidate;
        }
        return null;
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

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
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
