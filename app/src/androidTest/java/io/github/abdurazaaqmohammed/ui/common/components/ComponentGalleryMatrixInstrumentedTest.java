package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.*;

import android.app.Instrumentation;
import android.app.UiModeManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.plugins.themes.LocalThemes;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.main.LauncherIcons;

/** Gallery review with scoped font/RTL fixtures and restored OS night mode. */
@SdkSuppress(minSdkVersion = 30)
public class ComponentGalleryMatrixInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity activity;
    private Map<String, ?> preferencesBefore;
    private Map<String, ?> packPreferencesBefore;
    private String launcherBefore;
    private int nightModeBefore;
    private final List<String> createdThemes = new ArrayList<>();

    @Before
    public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        preferencesBefore = new HashMap<>(prefs().getAll());
        packPreferencesBefore = new HashMap<>(packPrefs().getAll());
        launcherBefore = LauncherIcons.selection(context);
        nightModeBefore = context.getSystemService(UiModeManager.class).getNightMode();
        ThemePacks.deactivate(context);
        prefs().edit().remove(ThemeRegistry.ACCENT_PREF_KEY)
                .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY).commit();
    }

    @After
    public void tearDown() throws Exception {
        close();
        instrumentation.runOnMainSync(() -> ComponentGalleryActivity.setReviewConfiguration(null));
        if (preferencesBefore == null) return;
        ThemePacks.deactivate(context);
        try {
            for (String id : createdThemes) assertTrue(LocalThemes.delete(context, id));
        } finally {
            try {
                restore(prefs(), preferencesBefore);
                restore(packPrefs(), packPreferencesBefore);
                ThemePacks.invalidateCachedSnapshot();
                LauncherIcons.setSelection(context, launcherBefore);
                instrumentation.runOnMainSync(() -> ThemeRegistry.reload(context));
            } finally {
                setSystemNightMode(new String[]{"auto", "no", "yes", "custom"}[nightModeBefore]);
            }
        }
    }

    @Test
    public void systemAndBuiltInThemesAtLargeFontAndRtl() throws Exception {
        review("system_light", BuiltInThemes.SYSTEM_DEFAULT_ID, false, 1f, false);
        review("system_dark", BuiltInThemes.SYSTEM_DEFAULT_ID, false, 1f, true);
        review("light_rtl_large", BuiltInThemes.LIGHT_ID, true, 1.3f, false);
        review("dark_rtl_large", BuiltInThemes.DARK_ID, true, 1.3f, false);
        review("black_rtl_large", BuiltInThemes.BLACK_ID, true, 1.3f, false);
    }

    @Test
    public void landscapeOverlaysAtLargeFontAndRtl() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            String name = theme + "_landscape_rtl_large";
            review(name, theme, true, 1.3f, false, true);
            reviewRemainingOverlays(name);
        }
    }

    @Test
    public void presetAndCustomAccentRolesReachGalleryControls() throws Exception {
        prefs().edit().putString(ThemeRegistry.ACCENT_PREF_KEY, "preset:Red").commit();
        review("preset_red", BuiltInThemes.LIGHT_ID, false, 1f, false);
        assertAccent(0xFFC62828);
        close();
        prefs().edit().putString(ThemeRegistry.ACCENT_PREF_KEY, "custom")
                .putInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0xFF00695C).commit();
        review("custom_black_rtl_large", BuiltInThemes.BLACK_ID, true, 1.3f, false);
        assertAccent(0xFF00695C);
        assertEquals("Custom accent keeps the pure black surface", Color.BLACK,
                color(activity, com.google.android.material.R.attr.colorSurface));
    }

    @Test
    public void paletteAndColorlessPacksPreservePrecedence() throws Exception {
        prefs().edit().putString(ThemeRegistry.ACCENT_PREF_KEY, "custom")
                .putInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0xFF00695C).commit();
        for (boolean dark : new boolean[]{false, true}) {
            LocalThemes.Draft draft = LocalThemes.newDraft("Gallery palette " + dark, dark);
            draft.colors.put("colorPrimary", dark ? 0xFFFFB4AB : 0xFF904B40);
            String id = LocalThemes.saveAndApply(context, draft);
            assertNotNull(id);
            createdThemes.add(id);
            review(dark ? "pack_dark_rtl_large" : "pack_light", BuiltInThemes.LIGHT_ID,
                    dark, dark ? 1.3f : 1f, false);
            assertEquals("Pack palette wins over user accent", (int) draft.colors.get("colorPrimary"),
                    color(activity, com.google.android.material.R.attr.colorPrimary));
            close();
            ThemePacks.deactivate(context);
        }
        LocalThemes.Draft colorless = LocalThemes.newDraft("Gallery colorless", false);
        colorless.colors.clear();
        colorless.colors.put("status_bar", Color.BLACK);
        String id = LocalThemes.saveAndApply(context, colorless);
        assertNotNull(id);
        createdThemes.add(id);
        review("colorless_custom", BuiltInThemes.LIGHT_ID, false, 1f, false);
        assertAccent(0xFF00695C);
    }

    private void review(String name, String theme, boolean rtl, float fontScale, boolean systemDark)
            throws Exception {
        review(name, theme, rtl, fontScale, systemDark, false);
    }

    private void review(String name, String theme, boolean rtl, float fontScale,
                        boolean systemDark, boolean landscape) throws Exception {
        close();
        // FOLLOW_SYSTEM reads the real application/OS mode through AppCompat;
        // changing only a wrapped activity Configuration would fake that path.
        setSystemNightMode(systemDark ? "yes" : "no");
        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        configuration.fontScale = fontScale;
        configuration.setLocale(Locale.forLanguageTag(rtl ? "ar" : "en"));
        instrumentation.runOnMainSync(() -> {
            ComponentGalleryActivity.setReviewConfiguration(configuration);
            ThemeRegistry.setCurrentId(context, theme);
        });
        activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        if (landscape && activity.getResources().getConfiguration().orientation
                != Configuration.ORIENTATION_LANDSCAPE) {
            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                    ComponentGalleryActivity.class.getName(), null, false);
            try {
                instrumentation.runOnMainSync(() -> activity.setRequestedOrientation(
                        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
                activity = (ComponentGalleryActivity) monitor.waitForActivityWithTimeout(5000);
                assertNotNull("Rotation recreates the gallery", activity);
                instrumentation.waitForIdleSync();
            } finally {
                instrumentation.removeMonitor(monitor);
            }
        }
        awaitFrame();
        if (landscape) {
            assertEquals(Configuration.ORIENTATION_LANDSCAPE,
                    activity.getResources().getConfiguration().orientation);
            assertTrue("Real landscape window", activity.getWindow().getDecorView().getWidth()
                    > activity.getWindow().getDecorView().getHeight());
        }
        assertEquals(fontScale, activity.getResources().getConfiguration().fontScale, .01f);
        assertEquals(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR,
                activity.getWindow().getDecorView().getLayoutDirection());
        boolean expectedDark = theme.equals(BuiltInThemes.SYSTEM_DEFAULT_ID) ? systemDark
                : theme.equals(BuiltInThemes.DARK_ID) || theme.equals(BuiltInThemes.BLACK_ID);
        if (ThemePacks.active(context) == null) {
            assertEquals("Activity must use the requested day/night configuration", expectedDark,
                    (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                            == Configuration.UI_MODE_NIGHT_YES);
        }
        instrumentation.runOnMainSync(() -> {
            int surface = color(activity, com.google.android.material.R.attr.colorSurface);
            TextView state = (TextView) activity.findTagged("gallery_state");
            assertReadable(state.getCurrentTextColor(), surface);
            TextInputLayout field = (TextInputLayout) activity.findTagged("gallery_name");
            assertReadable(field.getEditText().getCurrentTextColor(), surface);
            for (String tag : new String[]{"gallery_apply", "gallery_dialogs", "gallery_popup",
                    "gallery_close", "gallery_checkbox", "gallery_switch", "gallery_icon"}) {
                TextView control = (TextView) activity.findTagged(tag);
                assertNotNull(control);
                assertTrue("Touch target: " + tag + " measured " + control.getHeight(), control.getHeight()
                        >= Math.round(48 * activity.getResources().getDisplayMetrics().density));
                assertNotNull(control.getLayout());
                for (int line = 0; line < control.getLineCount(); line++) {
                    assertEquals("Untruncated label: " + tag, 0, control.getLayout().getEllipsisCount(line));
                }
                assertTrue("Text fits vertically: " + tag, control.getLayout().getHeight()
                        <= control.getHeight() - control.getCompoundPaddingTop()
                                - control.getCompoundPaddingBottom());
            }
        });
        capturePages(name);
        instrumentation.runOnMainSync(activity::showInputSample);
        instrumentation.waitForIdleSync();
        awaitFrame();
        AlertDialog input = activity.lastDialog();
        save(input.getWindow().getDecorView(), name + "_input");
        instrumentation.runOnMainSync(input::cancel);
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(activity::showProgressSample);
        instrumentation.waitForIdleSync();
        awaitFrame();
        AlertDialog progress = activity.lastDialog();
        save(progress.getWindow().getDecorView(), name + "_progress");
        if (landscape) saveScreen(name + "_progress_window");
        instrumentation.runOnMainSync(() -> progress.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
        instrumentation.waitForIdleSync();
        assertFalse("Progress sample can be closed", progress.isShowing());
    }

    private void assertAccent(int seed) {
        int expected = MaterialColors.getColorRoles(activity, seed).getAccent();
        assertEquals(expected, color(activity, com.google.android.material.R.attr.colorPrimary));
        TextView apply = (TextView) activity.findTagged("gallery_apply");
        assertEquals("Controls inherit the activity accent", expected,
                color(apply.getContext(), com.google.android.material.R.attr.colorPrimary));
    }

    private void reviewRemainingOverlays(String name) throws Exception {
        openSample(0);
        AlertDialog confirm = activity.lastDialog();
        save(confirm.getWindow().getDecorView(), name + "_confirm");
        saveScreen(name + "_confirm_window");
        instrumentation.runOnMainSync(confirm::cancel);
        instrumentation.waitForIdleSync();

        openSample(2);
        AlertDialog single = activity.lastDialog();
        save(single.getWindow().getDecorView(), name + "_single");
        instrumentation.runOnMainSync(single::cancel);
        instrumentation.waitForIdleSync();

        boolean checked = activity.captureState().getBoolean("checked");
        boolean switched = activity.captureState().getBoolean("switched");
        openSample(3);
        AlertDialog multi = activity.lastDialog();
        clickChoice(multi, 0);
        clickChoice(multi, 1);
        save(multi.getWindow().getDecorView(), name + "_multi");
        instrumentation.runOnMainSync(multi::cancel);
        instrumentation.waitForIdleSync();
        assertEquals("Cancel preserves checkbox", checked, activity.captureState().getBoolean("checked"));
        assertEquals("Cancel preserves switch", switched, activity.captureState().getBoolean("switched"));
        openSample(3);
        multi = activity.lastDialog();
        clickChoice(multi, 0);
        clickChoice(multi, 1);
        final AlertDialog apply = multi;
        instrumentation.runOnMainSync(() -> apply.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        instrumentation.waitForIdleSync();
        assertEquals("Apply commits checkbox", !checked, activity.captureState().getBoolean("checked"));
        assertEquals("Apply commits switch", !switched, activity.captureState().getBoolean("switched"));
    }

    /** Enter samples through the visible gallery picker, preserving the real wiring. */
    private void openSample(int position) throws Exception {
        instrumentation.runOnMainSync(() -> activity.findTagged("gallery_dialogs").performClick());
        instrumentation.waitForIdleSync();
        clickChoice(activity.lastDialog(), position);
        awaitFrame();
        assertTrue("Sample opens", activity.lastDialog().isShowing());
    }

    private void clickChoice(AlertDialog dialog, int position) {
        instrumentation.runOnMainSync(() -> {
            ListView list = dialog.getListView();
            assertNotNull(list);
            View row = list.getAdapter().getView(position, null, list);
            assertTrue(list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private void capturePages(String name) throws Exception {
        View decor = activity.getWindow().getDecorView();
        ScrollView scroll = findScroll(decor);
        assertNotNull(scroll);
        int page = 0;
        while (true) {
            save(decor, name + "_page" + page++);
            int before = scroll.getScrollY();
            instrumentation.runOnMainSync(() -> scroll.scrollBy(0, Math.max(1, scroll.getHeight() * 4 / 5)));
            awaitFrame();
            if (before == scroll.getScrollY()) break;
            assertTrue("Scrolling must terminate", page < 40);
        }
    }

    private void awaitFrame() throws Exception {
        CountDownLatch drawn = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.getWindow().getDecorView()
                .postOnAnimation(() -> activity.getWindow().getDecorView().postOnAnimation(drawn::countDown)));
        assertTrue("Frame completed", drawn.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

    private void save(View view, String name) throws Exception {
        File dir = new File(context.getExternalFilesDir(null), "gallery_matrix");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        instrumentation.runOnMainSync(() -> view.draw(new Canvas(bitmap)));
        try (FileOutputStream output = new FileOutputStream(new File(dir, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            bitmap.recycle();
        }
    }

    /** Compositor capture also preserves hardware outline clipping around dialogs. */
    private void saveScreen(String name) throws Exception {
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull("Rendered screen is available", bitmap);
        File dir = new File(context.getExternalFilesDir(null), "gallery_matrix");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        try (FileOutputStream output = new FileOutputStream(new File(dir, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            bitmap.recycle();
        }
    }

    private void close() {
        if (activity == null) return;
        instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
        activity = null;
    }

    private void setSystemNightMode(String mode) throws Exception {
        try (FileInputStream input = new ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.getUiAutomation().executeShellCommand("cmd uimode night " + mode));
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            assertTrue("System night mode changed: " + output.toString("UTF-8"),
                    output.toString("UTF-8").toLowerCase(Locale.ROOT).contains(mode));
        }
        instrumentation.waitForIdleSync();
    }

    private static int color(Context context, int attribute) {
        return MaterialColors.getColor(context, attribute, Color.TRANSPARENT);
    }

    private static void assertReadable(int foreground, int background) {
        assertTrue("Normal text contrast >= 4.5:1", ColorUtils.calculateContrast(foreground, background) >= 4.5);
    }

    private static ScrollView findScroll(View view) {
        if (view instanceof ScrollView) return (ScrollView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = findScroll(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private SharedPreferences prefs() {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    private SharedPreferences packPrefs() {
        return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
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
            else if (value instanceof Set) editor.putStringSet(key, (Set<String>) value);
        }
        assertTrue("Preferences restored", editor.commit());
    }
}
