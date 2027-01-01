package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.util.misc.SettingsAutoBackupManager;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.files.settings.MainSettingsActivity;

/** Production tabbed settings chrome and controller wiring in the isolated package. */
@SdkSuppress(minSdkVersion = 30)
public class MainSettingsThemeInstrumentedTest {
    private static final int[] TAB_IDS = {R.id.nav_files, R.id.nav_root, R.id.nav_general,
            R.id.nav_behavior, R.id.nav_other};
    private static final int[] TAB_LABELS = {R.string.files, R.string.root, R.string.general,
            R.string.behavior, R.string.other};
    private static final int[] PAGE_ANCHORS = {R.id.sectionFoldersCard, R.id.sectionElevatedCard,
            R.id.sectionThemeCard, R.id.sectionHapticCard, R.id.sectionBottomBarCard};
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainSettingsActivity activity;
    private Map<String, ?> preferencesBefore;
    private Map<String, ?> packPreferencesBefore;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        preferencesBefore = new HashMap<>(prefs().getAll());
        packPreferencesBefore = new HashMap<>(packPrefs().getAll());
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            assertTrue(prefs().edit().remove("main_settings_tab_v2")
                    .putBoolean("settings_unified_layout", false)
                    .remove(ThemeRegistry.ACCENT_PREF_KEY).remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                    .putString("working_mode", "non_root").putString("su_command", "")
                    .putString("date_format", "yyyy-MM-dd").putInt("search_history_limit", 50)
                    .putBoolean("gen_backup", true).putBoolean("player_open_activity", false)
                    .putBoolean("checkForUpdates", true).commit());
        });
    }

    @After public void tearDown() throws Exception {
        try {
            close();
        } finally {
            if (preferencesBefore != null) {
                // Restore after destruction: onPause persists SU/date/history as well as the tab.
                restore(prefs(), preferencesBefore);
                restore(packPrefs(), packPreferencesBefore);
                ThemePacks.invalidateCachedSnapshot();
                instrumentation.runOnMainSync(() -> ThemeRegistry.reload(context));
            }
        }
    }

    @Test public void renderedChromeAcrossBuiltInThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            open(theme);
            Bitmap screenshot = capture(theme);
            try {
                instrumentation.runOnMainSync(() -> {
                    MaterialToolbar toolbar = toolbar();
                    assertEquals(activity.getString(R.string.general), toolbar.getTitle());
                    assertNotNull(toolbar.getNavigationIcon());
                    assertEquals(activity.getString(androidx.appcompat.R.string.abc_action_bar_up_description),
                            toolbar.getNavigationContentDescription());
                    assertTrue(toolbar.isShown());
                    assertTrue(toolbar.getHeight() > 0);
                    TextView title = shownText(toolbar, toolbar.getTitle());
                    assertNotNull("Rendered settings title", title);
                    assertTrue("Title contrasts with the rendered toolbar in " + theme,
                            ColorUtils.calculateContrast(title.getCurrentTextColor(),
                                    pixelAt(screenshot, toolbar, toolbar.getWidth() - 3,
                                            toolbar.getHeight() / 2)) >= 4.5);
                    assertEquals(2, pager().getCurrentItem());
                    assertEquals(R.id.nav_general, nav().getSelectedItemId());
                    assertEquals(TAB_IDS.length, nav().getMenu().size());
                    SeekBar fileSizeSeek = activity.findViewById(R.id.fileSizeSeek);
                    assertEquals("File size slider keeps its configured maximum", 80,
                            fileSizeSeek.getMax());
                    View accentColorRow = activity.findViewById(R.id.accentColorRow);
                    int minimumTouchTarget = Math.round(48f * activity.getResources()
                            .getDisplayMetrics().density);
                    assertTrue("Accent color row meets the 48dp touch target",
                            accentColorRow.getHeight() >= minimumTouchTarget);
                    int navSurface = pixelAt(screenshot, nav(), 2, nav().getHeight() / 2);
                    for (int i = 0; i < TAB_IDS.length; i++) {
                        assertEquals(TAB_IDS[i], nav().getMenu().getItem(i).getItemId());
                        assertEquals(activity.getString(TAB_LABELS[i]),
                                nav().getMenu().getItem(i).getTitle().toString());
                        TextView label = shownText(nav().findViewById(TAB_IDS[i]),
                                activity.getString(TAB_LABELS[i]));
                        assertNotNull("Every tab keeps its visible label", label);
                        assertTrue("Tab label contrasts with rendered navigation in " + theme,
                                ColorUtils.calculateContrast(label.getCurrentTextColor(), navSurface) >= 4.5);
                        assertNotNull(label.getLayout());
                        for (int line = 0; line < label.getLineCount(); line++) {
                            assertEquals("Tab label fits", 0, label.getLayout().getEllipsisCount(line));
                        }
                    }
                    Rect root = bounds(activity.findViewById(R.id.settingsActivityRoot));
                    assertEquals("Toolbar meets the pager", bounds(toolbar).bottom, bounds(pager()).top);
                    assertEquals("Pager meets navigation", bounds(pager()).bottom, bounds(nav()).top);
                    assertEquals("No unused footer below navigation", root.bottom, bounds(nav()).bottom);
                    assertSinglePageScroll(2);
                    if (BuiltInThemes.BLACK_ID.equals(theme)) {
                        assertEquals("Black keeps its rendered page surface; "
                                        + surfaceDetails(activity.getWindow().getDecorView(),
                                        bounds(pager()).left + 2, bounds(pager()).top + 2), Color.BLACK,
                                pixelAt(screenshot, pager(), 2, 2));
                    }
                });
            } finally {
                screenshot.recycle();
            }
            close();
        }
    }

    @Test public void tabNavigationKeepsPagesAndImmediateSettingCallbacks() throws Exception {
        open(BuiltInThemes.LIGHT_ID);
        CompoundButton[] backup = new CompoundButton[1];
        for (int tab = 0; tab < TAB_IDS.length; tab++) {
            selectTab(tab);
            int selected = tab;
            instrumentation.runOnMainSync(() -> {
                assertSinglePageScroll(selected);
                if (selected == 0) {
                    backup[0] = activity.findViewById(R.id.backupSwitch);
                    assertTrue(backup[0].isChecked());
                    backup[0].performClick();
                    assertFalse(prefs().getBoolean("gen_backup", true));
                } else if (selected == 1) {
                    // The working-mode dropdown is gone; the Root page now
                    // exposes the three always-visible channel switches.
                    MaterialSwitch rootChannel = activity.findViewById(R.id.rootChannelToggle);
                    MaterialSwitch dhizukuChannel = activity.findViewById(R.id.dhizukuChannelToggle);
                    MaterialSwitch shizukuChannel = activity.findViewById(R.id.shizukuChannelToggle);
                    assertNotNull("Root page retains its channel switches", rootChannel);
                    assertNotNull(dhizukuChannel);
                    assertNotNull(shizukuChannel);
                    assertFalse("Fresh install keeps every channel off", rootChannel.isChecked());
                    assertFalse(dhizukuChannel.isChecked());
                    assertFalse(shizukuChannel.isChecked());
                    MaterialButtonToggleGroup themes = activity.findViewById(R.id.themeToggleGroup);
                    assertEquals(R.id.lightThemeButton, themes.getCheckedButtonId());
                    assertTrue(activity.findViewById(R.id.accentColorRow).hasOnClickListeners());
                } else if (selected == 3) {
                    CompoundButton player = activity.findViewById(R.id.playerModeToggle);
                    assertFalse(player.isChecked());
                    player.performClick();
                    assertTrue(prefs().getBoolean("player_open_activity", false));
                } else if (selected == 4) {
                    // checkUpdateNow lives on the Other page only. Toggling the
                    // switch here flips the pref, so assert it on this tab only.
                    CompoundButton updates = activity.findViewById(R.id.checkUpdatesToggle);
                    View checkNow = activity.findViewById(R.id.checkUpdateNow);
                    assertEquals(View.GONE, checkNow.getVisibility());
                    updates.performClick();
                    assertFalse(prefs().getBoolean("checkForUpdates", true));
                    assertEquals(View.VISIBLE, checkNow.getVisibility());
                    assertTrue(checkNow.hasOnClickListeners());
                }
            });
        }
        selectTab(0);
        instrumentation.runOnMainSync(() -> {
            assertSame("Tab changes keep the existing controller-bound page", backup[0],
                    activity.findViewById(R.id.backupSwitch));
            assertFalse(backup[0].isChecked());
        });
        // Exercise the pager -> navigation callback separately from tab clicks.
        instrumentation.runOnMainSync(() -> pager().setCurrentItem(3, false));
        settle();
        instrumentation.runOnMainSync(() -> {
            assertEquals(R.id.nav_behavior, nav().getSelectedItemId());
            assertTrue(((CompoundButton) activity.findViewById(R.id.playerModeToggle)).isChecked());
            assertSinglePageScroll(3);
        });
    }

    @Test public void recreationThemeCallbackAndUpPreserveTabAndPersistedDrafts() throws Exception {
        open(BuiltInThemes.LIGHT_ID);
        selectTab(3);
        instrumentation.runOnMainSync(() -> {
            ((EditText) activity.findViewById(R.id.searchHistoryLimitEt)).setText("137");
            // The date-format dialog persists this pref at pick time; seed it directly.
            prefs().edit().putString("date_format", "yyyy/MM/dd").apply();
            ((EditText) activity.findViewById(R.id.suCommandEt)).setText("su");
            activity.findViewById(R.id.playerModeToggle).performClick();
        });
        recreateBy(() -> activity.recreate());
        assertPersistedDrafts();
        instrumentation.runOnMainSync(() -> {
            assertEquals(3, pager().getCurrentItem());
            assertEquals(R.id.nav_behavior, nav().getSelectedItemId());
            assertEquals("137", ((EditText) activity.findViewById(R.id.searchHistoryLimitEt))
                    .getText().toString());
            assertTrue(((CompoundButton) activity.findViewById(R.id.playerModeToggle)).isChecked());
        });
        selectTab(2);
        recreateBy(() -> activity.findViewById(R.id.darkThemeButton).performClick());
        instrumentation.runOnMainSync(() -> {
            assertEquals(BuiltInThemes.DARK_ID, ThemeRegistry.getCurrentId(context));
            assertEquals(2, pager().getCurrentItem());
            assertEquals(R.id.nav_general, nav().getSelectedItemId());
            MaterialButtonToggleGroup themes = activity.findViewById(R.id.themeToggleGroup);
            assertEquals(R.id.darkThemeButton, themes.getCheckedButtonId());
        });
        selectTab(3);
        instrumentation.runOnMainSync(() -> {
            View up = null;
            for (int i = 0; i < toolbar().getChildCount(); i++) {
                View child = toolbar().getChildAt(i);
                if (toolbar().getNavigationContentDescription().equals(child.getContentDescription())) {
                    up = child;
                    break;
                }
            }
            assertNotNull("Up has an accessible control", up);
            assertTrue(up.performClick());
            assertTrue(activity.isFinishing());
        });
        close();
        assertEquals(3, prefs().getInt("main_settings_tab_v2", -1));
        assertPersistedDrafts();
        open(BuiltInThemes.DARK_ID);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Reopening uses the existing tab preference", 3, pager().getCurrentItem());
            assertEquals(R.id.nav_behavior, nav().getSelectedItemId());
            assertTrue(((CompoundButton) activity.findViewById(R.id.playerModeToggle)).isChecked());
            assertEquals("137", ((EditText) activity.findViewById(R.id.searchHistoryLimitEt))
                    .getText().toString());
        });
    }

    /**
     * Unified single-page mode (§8.55/§8.86): the mode renders without the
     * pager/navigation, the auto-backup and hide-header switches persist, drafts
     * and scroll survive recreation, and flipping the layout toggle lands back
     * on tabbed General with drafts intact.
     */
    @Test public void unifiedModeKeepsNewSwitchesDraftsAndScroll() throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(prefs().edit()
                .putBoolean("settings_unified_layout", true)
                .putBoolean("auto_settings_backup_enabled", false)
                .putBoolean("sidebar_hide_section_headers", false)
                .putBoolean("right_menu_hide_section_headers", false)
                .commit()));
        open(BuiltInThemes.LIGHT_ID);
        Bitmap screenshot = capture("unified-light");
        try {
            instrumentation.runOnMainSync(() -> {
                assertNull("Unified mode has no pager", activity.findViewById(R.id.settingsPager));
                assertNull("Unified mode has no bottom navigation",
                        activity.findViewById(R.id.settingsBottomNav));
                MaterialToolbar toolbar = toolbar();
                assertEquals(activity.getString(R.string.settings), toolbar.getTitle());
                TextView title = shownText(toolbar, toolbar.getTitle());
                assertNotNull("Rendered unified toolbar title", title);
                assertTrue("Unified toolbar title contrasts in light",
                        ColorUtils.calculateContrast(title.getCurrentTextColor(),
                                pixelAt(screenshot, toolbar, toolbar.getWidth() - 3,
                                        toolbar.getHeight() / 2)) >= 4.5);

                MaterialSwitch layoutToggle = activity.findViewById(R.id.settingsLayoutToggle);
                assertNotNull("Layout toggle present on General section", layoutToggle);
                assertTrue("Layout toggle reflects unified mode", layoutToggle.isChecked());

                // One NestedScrollView hosts every unified section.
                int nestedScrolls = 0;
                for (ViewParent parent = activity.findViewById(R.id.sectionHapticCard).getParent();
                     parent instanceof View; parent = parent.getParent()) {
                    if (parent instanceof NestedScrollView) nestedScrolls++;
                }
                assertEquals("Unified sections share one scroll viewport", 1, nestedScrolls);

                CompoundButton autoBackup = activity.findViewById(R.id.autoBackupSettingsSwitch);
                assertNotNull("Auto-backup switch present", autoBackup);
                assertFalse("Auto-backup starts from seeded pref", autoBackup.isChecked());
                TextView summary = activity.findViewById(R.id.autoBackupSettingsSummary);
                assertEquals(activity.getString(R.string.auto_backup_settings_summary),
                        summary.getText().toString());
                TextView path = activity.findViewById(R.id.autoBackupPathText);
                assertTrue("Backup path summary shows the target file",
                        path.getText().toString().contains(
                                SettingsAutoBackupManager.getAutoBackupFile(activity).getPath()));
                assertEquals("Summary uses the variant text role",
                        MaterialColors.getColor(summary, com.google.android.material.R.attr.colorOnSurfaceVariant),
                        summary.getCurrentTextColor());
                assertEquals("Path uses the variant text role",
                        MaterialColors.getColor(path, com.google.android.material.R.attr.colorOnSurfaceVariant),
                        path.getCurrentTextColor());

                CompoundButton sidebarHide = activity.findViewById(R.id.sidebarHideHeadersToggle);
                CompoundButton rightHide = activity.findViewById(R.id.rightMenuHideHeadersToggle);
                assertNotNull("Sidebar hide-headers switch present", sidebarHide);
                assertNotNull("Right-menu hide-headers switch present", rightHide);
                assertFalse(sidebarHide.isChecked());
                assertFalse(rightHide.isChecked());

                autoBackup.performClick();
                sidebarHide.performClick();
                rightHide.performClick();
                assertTrue(prefs().getBoolean("auto_settings_backup_enabled", false));
                assertTrue(prefs().getBoolean("sidebar_hide_section_headers", false));
                assertTrue(prefs().getBoolean("right_menu_hide_section_headers", false));

                ((EditText) activity.findViewById(R.id.searchHistoryLimitEt)).setText("137");
                // The date-format dialog persists this pref at pick time; seed it directly.
                prefs().edit().putString("date_format", "yyyy/MM/dd").apply();
                ((EditText) activity.findViewById(R.id.suCommandEt)).setText("su");
                ((CompoundButton) activity.findViewById(R.id.playerModeToggle)).performClick();
            });
        } finally {
            screenshot.recycle();
        }

        // Scroll deep into the unified page, then recreate: scroll offset,
        // switch states and drafts ride the saved state / persisted prefs.
        AtomicInteger scrollY = new AtomicInteger();
        instrumentation.runOnMainSync(() -> {
            NestedScrollView scroll = unifiedScroll();
            scroll.scrollTo(0, 600);
            scrollY.set(scroll.getScrollY());
        });
        assertTrue("Unified page scrolls", scrollY.get() >= 500);
        recreateBy(() -> activity.recreate());
        assertPersistedDrafts();
        instrumentation.runOnMainSync(() -> {
            assertNull("Still unified after recreation",
                    activity.findViewById(R.id.settingsPager));
            assertTrue(((CompoundButton) activity.findViewById(R.id.autoBackupSettingsSwitch)).isChecked());
            assertTrue(((CompoundButton) activity.findViewById(R.id.sidebarHideHeadersToggle)).isChecked());
            assertTrue(((CompoundButton) activity.findViewById(R.id.rightMenuHideHeadersToggle)).isChecked());
            assertTrue(((MaterialSwitch) activity.findViewById(R.id.settingsLayoutToggle)).isChecked());
            assertTrue("Scroll offset restored after recreation",
                    unifiedScroll().getScrollY() >= 500);
        });

        // Flipping the layout toggle recreates into tabbed mode on General.
        recreateBy(() -> activity.findViewById(R.id.settingsLayoutToggle).performClick());
        assertPersistedDrafts();
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Tabbed mode restores the pager", pager());
            assertNotNull("Tabbed mode restores navigation", nav());
            assertEquals("Layout flip lands on General", 2, pager().getCurrentItem());
            assertEquals(R.id.nav_general, nav().getSelectedItemId());
            assertFalse("Layout toggle reflects tabbed mode",
                    ((MaterialSwitch) activity.findViewById(R.id.settingsLayoutToggle)).isChecked());
        });
    }

    private NestedScrollView unifiedScroll() {
        View anchor = activity.findViewById(R.id.sectionHapticCard);
        assertNotNull("Behavior section present in unified page", anchor);
        for (ViewParent parent = anchor.getParent(); parent instanceof View;
             parent = parent.getParent()) {
            if (parent instanceof NestedScrollView scroll) return scroll;
        }
        throw new AssertionError("Unified NestedScrollView not found");
    }

    private void assertPersistedDrafts() {
        assertEquals("su", prefs().getString("su_command", null));
        assertEquals("yyyy/MM/dd", prefs().getString("date_format", null));
        assertEquals(137, prefs().getInt("search_history_limit", -1));
        assertTrue(prefs().getBoolean("player_open_activity", false));
    }

    private void assertSinglePageScroll(int tab) {
        View anchor = activity.findViewById(PAGE_ANCHORS[tab]);
        assertNotNull("Existing page ID is available", anchor);
        ScrollView scroll = null;
        for (ViewParent parent = anchor.getParent(); parent instanceof View; parent = parent.getParent()) {
            if (parent instanceof ScrollView) {
                assertNull("Page must have one scrolling viewport", scroll);
                scroll = (ScrollView) parent;
            }
            assertFalse("No extra scaffold scrolling", parent instanceof NestedScrollView);
        }
        assertNotNull("Page retains its own ScrollView", scroll);
        assertTrue("Selected page is shown", anchor.isShown());
        assertEquals(pager().getHeight(), scroll.getHeight());
    }

    private void selectTab(int tab) throws Exception {
        CountDownLatch idle = new CountDownLatch(1);
        ViewPager2.OnPageChangeCallback callback = new ViewPager2.OnPageChangeCallback() {
            @Override public void onPageScrollStateChanged(int state) {
                if (state == ViewPager2.SCROLL_STATE_IDLE && pager().getCurrentItem() == tab) {
                    idle.countDown();
                }
            }
        };
        instrumentation.runOnMainSync(() -> {
            pager().registerOnPageChangeCallback(callback);
            assertTrue("Select the rendered tab", nav().findViewById(TAB_IDS[tab]).performClick());
            if (pager().getCurrentItem() == tab && pager().getScrollState() == ViewPager2.SCROLL_STATE_IDLE) {
                idle.countDown();
            }
        });
        try {
            assertTrue("Tab navigation settles", idle.await(5, TimeUnit.SECONDS));
            settle();
            instrumentation.runOnMainSync(() -> {
                assertEquals(tab, pager().getCurrentItem());
                assertEquals(TAB_IDS[tab], nav().getSelectedItemId());
            });
        } finally {
            instrumentation.runOnMainSync(() -> pager().unregisterOnPageChangeCallback(callback));
        }
    }

    private void recreateBy(Runnable action) throws Exception {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                MainSettingsActivity.class.getName(), null, false);
        try {
            MainSettingsActivity previous = activity;
            instrumentation.runOnMainSync(action);
            Activity restored = monitor.waitForActivityWithTimeout(10000);
            assertNotNull("Recreation completes", restored);
            assertNotSame(previous, restored);
            activity = (MainSettingsActivity) restored;
            settle();
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private void open(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        activity = (MainSettingsActivity) instrumentation.startActivitySync(
                new Intent(context, MainSettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        settle();
    }

    private void close() throws Exception {
        if (activity == null) return;
        MainSettingsActivity closing = activity;
        CountDownLatch destroyed = new CountDownLatch(1);
        ActivityLifecycleCallback callback = (changed, stage) -> {
            if (changed == closing && stage == Stage.DESTROYED) destroyed.countDown();
        };
        instrumentation.runOnMainSync(() -> {
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
            if (closing.isDestroyed()) destroyed.countDown();
            else closing.finish();
        });
        try {
            assertTrue("Settings closes before restoring preferences", destroyed.await(5, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
            activity = null;
        } finally {
            instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance()
                    .removeLifecycleCallback(callback));
        }
    }

    private void settle() throws Exception {
        instrumentation.waitForIdleSync();
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.getWindow().getDecorView().postOnAnimation(() ->
                activity.getWindow().getDecorView().postOnAnimation(frames::countDown)));
        assertTrue("Settings frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.getUiAutomation().waitForIdle(500, 5000);
    }

    private Bitmap capture(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> android.util.Log.i("SettingsSurface", theme + " focus=" + activity.hasWindowFocus()
                + " " + surfaceDetails(activity.getWindow().getDecorView(), 2, bounds(toolbar()).bottom + 2)));
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(bitmap);
        File directory = new File(context.getExternalFilesDir(null), "main_settings");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        try (FileOutputStream output = new FileOutputStream(new File(directory, theme + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        }
        return bitmap;
    }

    private String surfaceDetails(View view, int x, int y) {
        if (!bounds(view).contains(x, y) || !view.isShown()) return "";
        StringBuilder detail = new StringBuilder(view.getClass().getSimpleName());
        detail.append(" id=").append(view.getId()).append(" context=")
                .append(view.getContext().getClass().getSimpleName()).append(" surface=")
                .append(Integer.toHexString(MaterialColors.getColor(view.getContext(),
                        com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT)));
        android.graphics.drawable.Drawable background = view.getBackground();
        detail.append(" background=").append(background instanceof android.graphics.drawable.ColorDrawable color
                ? Integer.toHexString(color.getColor()) : background);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                String child = surfaceDetails(group.getChildAt(i), x, y);
                if (!child.isEmpty()) detail.append(" / ").append(child);
            }
        }
        return detail.toString();
    }

    private MaterialToolbar toolbar() { return activity.findViewById(R.id.settingsToolbar); }
    private ViewPager2 pager() { return activity.findViewById(R.id.settingsPager); }
    private BottomNavigationView nav() { return activity.findViewById(R.id.settingsBottomNav); }
    private SharedPreferences prefs() { return PreferenceManager.getDefaultSharedPreferences(context); }
    private SharedPreferences packPrefs() { return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE); }

    private static Rect bounds(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    private static int pixelAt(Bitmap bitmap, View view, int x, int y) {
        Rect rect = bounds(view);
        return bitmap.getPixel(rect.left + x, rect.top + y);
    }

    private static TextView shownText(View view, CharSequence text) {
        if (view instanceof TextView label && label.isShown() && text.toString().contentEquals(label.getText())) {
            return label;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = shownText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static void restore(SharedPreferences preferences, Map<String, ?> values) {
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Float) editor.putFloat(key, (Float) value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Set) editor.putStringSet(key, new HashSet<>((Set<String>) value));
        }
        assertTrue("Preferences restored", editor.commit());
    }
}
