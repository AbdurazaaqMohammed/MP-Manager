package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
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
import android.graphics.Rect;
import android.os.ParcelFileDescriptor;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.ColorUtils;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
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
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.LocalThemes;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePlugin;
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
                .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                .remove("current_palette_v2").remove(ThemeRegistry.ACCENT_STYLE_PREF_KEY).commit();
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
        }
    }

    @Test
    public void presetAndCustomAccentRolesReachGalleryControls() throws Exception {
        ThemeRegistry.applyAccentToPalette(context, "preset:Red", 0);
        review("preset_red", BuiltInThemes.LIGHT_ID, false, 1f, false);
        assertAccent(0xFFB3261E);
        close();
        ThemeRegistry.applyAccentToPalette(context, "custom", 0xFF00695C);
        review("custom_black_rtl_large", BuiltInThemes.BLACK_ID, true, 1.3f, false);
        assertAccent(0xFF00695C);
        assertEquals("Custom accent keeps the pure black surface", Color.BLACK,
                color(activity, com.google.android.material.R.attr.colorSurface));
    }

    @Test
    public void paletteAndColorlessPacksPreservePrecedence() throws Exception {
        ThemeRegistry.applyAccentToPalette(context, "custom", 0xFF00695C);
        for (boolean dark : new boolean[]{false, true}) {
            LocalThemes.Draft draft = LocalThemes.newDraft("Gallery palette " + dark, dark);
            draft.colors.put("colorPrimary", dark ? 0xFFFFB4AB : 0xFF904B40);
            String id = LocalThemes.saveAndApply(context, draft);
            assertNotNull(id);
            createdThemes.add(id);
            // Selecting a pack rewrites the palette from the pack and clears
            // the prior accent marker, so the pack's own colors show.
            assertNull("New pack clears the accent marker",
                    prefs().getString(ThemeRegistry.ACCENT_PREF_KEY, null));
            review(dark ? "pack_dark_rtl_large" : "pack_light", BuiltInThemes.LIGHT_ID,
                    dark, dark ? 1.3f : 1f, false);
            assertEquals("Pack palette wins after pack selection",
                    (int) draft.colors.get("colorPrimary"),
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
        ThemeRegistry.applyAccentToPalette(context, "custom", 0xFF00695C);
        review("colorless_custom", BuiltInThemes.LIGHT_ID, false, 1f, false);
        assertAccent(0xFF00695C);
    }

    @Test
    public void registeredPluginHookReachesGalleryAndDialogInput() throws Exception {
        String id = "gallery_review_plugin";
        ThemePlugin previous = ThemeRegistry.get(id);
        AtomicReference<Activity> appliedTo = new AtomicReference<>();
        ThemePlugin fixture = new ThemePlugin() {
            @Override public String id() { return id; }
            @Override public String displayName() { return "Gallery review plugin"; }
            @Override public int styleRes() { return R.style.Theme_MyApp_Dark; }
            @Override public int nightMode() { return AppCompatDelegate.MODE_NIGHT_YES; }
            @Override public void apply(Activity host) {
                host.getTheme().applyStyle(R.style.ThemeOverlay_Accent_Blue_Light, true);
                appliedTo.set(host);
            }
        };
        try {
            instrumentation.runOnMainSync(() -> ThemeRegistry.register(fixture));
            assertSame(fixture, ThemeRegistry.get(id));
            review("plugin_blue_dark_rtl_large", id, true, 1.3f, false);
            assertSame("Plugin hook runs for the gallery activity", activity, appliedTo.get());
            instrumentation.runOnMainSync(() -> {
                int primary = 0xFF495D92; // ThemeOverlay.Accent.Blue.Light palette.
                assertEquals("Hook palette reaches the activity", primary,
                        color(activity, com.google.android.material.R.attr.colorPrimary));
                assertEquals("Gallery controls inherit the plugin palette", primary,
                        color(activity.findTagged("gallery_apply").getContext(),
                                com.google.android.material.R.attr.colorPrimary));
            });

            openSample(1);
            AlertDialog input = activity.lastDialog();
            instrumentation.runOnMainSync(() -> {
                TextInputLayout field = input.getWindow().getDecorView()
                        .findViewWithTag("gallery_dialog_field");
                assertNotNull("Builder-context custom input is present", field);
                assertNotNull(field.getEditText());
                assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
                assertEquals("Custom input inherits the hook palette", 0xFF495D92,
                        color(field.getContext(), com.google.android.material.R.attr.colorPrimary));
                assertEquals("Input editor inherits the hook palette", 0xFF495D92,
                        color(field.getEditText().getContext(),
                                com.google.android.material.R.attr.colorPrimary));
                TypedValue positiveStyle = new TypedValue();
                assertTrue(field.getContext().getTheme().resolveAttribute(
                        androidx.appcompat.R.attr.buttonBarPositiveButtonStyle, positiveStyle, true));
                assertEquals("Custom content also inherits the builder's dialog overlay",
                        R.style.Widget_MPManager_Dialog_PositiveButton, positiveStyle.resourceId);
                assertReadable(field.getEditText().getCurrentTextColor(),
                        color(field.getContext(), com.google.android.material.R.attr.colorSurface));
            });
            instrumentation.runOnMainSync(input::cancel);
            instrumentation.waitForIdleSync();
        } finally {
            try {
                close();
            } finally {
                instrumentation.runOnMainSync(() -> {
                    ThemeRegistry.unregister(id);
                    if (previous != null) ThemeRegistry.register(previous);
                });
            }
        }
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
        int orientation = landscape ? Configuration.ORIENTATION_LANDSCAPE
                : Configuration.ORIENTATION_PORTRAIT;
        if (activity.getResources().getConfiguration().orientation != orientation) {
            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                    ComponentGalleryActivity.class.getName(), null, false);
            try {
                instrumentation.runOnMainSync(() -> activity.setRequestedOrientation(
                        landscape ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
                activity = (ComponentGalleryActivity) monitor.waitForActivityWithTimeout(5000);
                assertNotNull("Rotation recreates the gallery", activity);
                instrumentation.waitForIdleSync();
            } finally {
                instrumentation.removeMonitor(monitor);
            }
        }
        awaitFrame();
        assertEquals("Requested window orientation", orientation,
                activity.getResources().getConfiguration().orientation);
        View decor = activity.getWindow().getDecorView();
        assertTrue("Real " + (landscape ? "landscape" : "portrait") + " window", landscape
                ? decor.getWidth() > decor.getHeight() : decor.getHeight() > decor.getWidth());
        assertEquals(fontScale, activity.getResources().getConfiguration().fontScale, .01f);
        assertEquals(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR,
                activity.getWindow().getDecorView().getLayoutDirection());
        int nightMode = ThemeRegistry.modeFor(context, theme);
        boolean expectedDark = nightMode == AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM ? systemDark
                : nightMode == AppCompatDelegate.MODE_NIGHT_YES;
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
        captureFieldStates(name);
        instrumentation.runOnMainSync(activity::showInputSample);
        instrumentation.waitForIdleSync();
        AlertDialog input = activity.lastDialog();
        saveDialog(input, name + "_input");
        instrumentation.runOnMainSync(input::cancel);
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(activity::showProgressSample);
        awaitFrame();
        AlertDialog progress = activity.lastDialog();
        saveDialog(progress, name + "_progress");
        instrumentation.runOnMainSync(() -> progress.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
        instrumentation.waitForIdleSync();
        assertFalse("Progress sample can be closed", progress.isShowing());
        reviewRemainingOverlays(name);
        reviewPopupPalette(name);
    }

    private void assertAccent(int seed) {
        boolean dark = ThemeRegistry.isDarkTheme(activity);
        int expected = new com.google.android.material.color.utilities.MaterialDynamicColors().primary().getArgb(
                new com.google.android.material.color.utilities.SchemeTonalSpot(
                        com.google.android.material.color.utilities.Hct.fromInt(seed), dark, 0.0));
        assertEquals("Accent uses the generated primary role",
                expected, color(activity, com.google.android.material.R.attr.colorPrimary));
        TextView apply = (TextView) activity.findTagged("gallery_apply");
        assertEquals("Controls inherit the activity accent", expected,
                color(apply.getContext(), com.google.android.material.R.attr.colorPrimary));
        assertReadable(color(activity, com.google.android.material.R.attr.colorOnPrimary), expected);
    }

    private void reviewRemainingOverlays(String name) throws Exception {
        openSample(0);
        AlertDialog confirm = activity.lastDialog();
        saveDialog(confirm, name + "_confirm");
        instrumentation.runOnMainSync(confirm::cancel);
        instrumentation.waitForIdleSync();

        openSample(2);
        AlertDialog single = activity.lastDialog();
        saveDialog(single, name + "_single");
        instrumentation.runOnMainSync(single::cancel);
        instrumentation.waitForIdleSync();

        boolean checked = activity.captureState().getBoolean("checked");
        boolean switched = activity.captureState().getBoolean("switched");
        openSample(3);
        AlertDialog multi = activity.lastDialog();
        clickChoice(multi, 0);
        clickChoice(multi, 1);
        saveDialog(multi, name + "_multi");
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

    /** Palette boundary only; selection, sizing and Back semantics have a dedicated popup test. */
    private void reviewPopupPalette(String name) throws Exception {
        instrumentation.runOnMainSync(() -> activity.findTagged("gallery_popup").performClick());
        instrumentation.waitForIdleSync();
        try {
            ListView list = findPopupList(2);
            assertNotNull("Gallery popup is displayed", list);
            awaitFrame(list);
            settleWindowCapture();
            Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
            assertNotNull("Rendered popup is available", screenshot);
            try {
                instrumentation.runOnMainSync(() -> {
                    assertTrue("Popup has rendered rows", list.getChildCount() > 0);
                    int[] location = new int[2];
                    list.getLocationOnScreen(location);
                    for (int i = 0; i < list.getChildCount(); i++) {
                        View row = list.getChildAt(i);
                        TextView title = row.findViewById(androidx.appcompat.R.id.title);
                        assertNotNull("Popup title is present", title);
                        assertTrue("Popup title is visible", title.isShown());
                        assertEquals("Popup inherits the applied on-surface palette",
                                color(activity, com.google.android.material.R.attr.colorOnSurface),
                                title.getCurrentTextColor());
                        int x = location[0] + list.getWidth() - 3;
                        int y = location[1] + row.getTop() + row.getHeight() / 2;
                        assertTrue("Popup surface is on screen", x >= 0 && y >= 0
                                && x < screenshot.getWidth() && y < screenshot.getHeight());
                        assertReadable(title.getCurrentTextColor(), screenshot.getPixel(x, y));
                    }
                });
                save(screenshot, name + "_popup_window");
            } finally {
                screenshot.recycle();
            }
        } finally {
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            instrumentation.waitForIdleSync();
        }
    }

    /** Enter samples through the visible gallery picker, preserving the real wiring. */
    private void openSample(int position) throws Exception {
        instrumentation.runOnMainSync(() -> activity.findTagged("gallery_dialogs").performClick());
        instrumentation.waitForIdleSync();
        clickChoice(activity.lastDialog(), position);
        awaitFrame();
        assertTrue("Sample opens", activity.lastDialog().isShowing());
    }

    private void clickChoice(AlertDialog dialog, int position) throws Exception {
        ListView list = dialog.getListView();
        assertNotNull(list);
        instrumentation.runOnMainSync(() -> list.setSelection(position));
        awaitFrame(list);
        instrumentation.runOnMainSync(() -> {
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertNotNull("Choice row is displayed", row);
            assertTrue("Choice row is visible", row.isShown());
            assertTrue(list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private void captureFieldStates(String name) throws Exception {
        TextInputLayout field = (TextInputLayout) activity.findTagged("gallery_name");
        TextInputLayout select = (TextInputLayout) activity.findTagged("gallery_select");
        MaterialAutoCompleteTextView dropdown = (MaterialAutoCompleteTextView) select.getEditText();
        ScrollView scroll = findView(activity.getWindow().getDecorView(), ScrollView.class);
        int scrollBefore = scroll.getScrollY();
        CharSequence errorBefore = field.getError();
        View focusBefore = activity.getCurrentFocus();
        try {
            instrumentation.runOnMainSync(() -> {
                activity.findTagged("gallery_apply").performClick();
                assertNotNull("Required field shows its error", field.getError());
                assertTrue("Invalid input has focus", field.getEditText().hasFocus());
                field.getEditText().requestRectangleOnScreen(new Rect(0, 0,
                        field.getEditText().getWidth(), field.getEditText().getHeight()), true);
            });
            awaitFrame();
            saveScreen(name + "_focused_error_window");
            instrumentation.runOnMainSync(() -> {
                MpFields.setError(field, errorBefore);
                dropdown.requestFocus();
                dropdown.requestRectangleOnScreen(new Rect(0, 0, dropdown.getWidth(), dropdown.getHeight()), true);
            });
            awaitFrame();
            instrumentation.runOnMainSync(dropdown::showDropDown);
            instrumentation.waitForIdleSync();
            ListView list = findPopupList(dropdown.getAdapter().getCount());
            assertNotNull("Real exposed dropdown is displayed", list);
            awaitFrame(list);
            instrumentation.runOnMainSync(() -> {
                View longOption = list.getChildAt(1 - list.getFirstVisiblePosition());
                assertNotNull("Long dropdown option is displayed", longOption);
                assertTrue("Long dropdown option is visible", longOption.isShown());
            });
            saveScreen(name + "_dropdown_window");
        } finally {
            instrumentation.runOnMainSync(() -> {
                dropdown.dismissDropDown();
                MpFields.setError(field, errorBefore);
                if (focusBefore != null) focusBefore.requestFocus();
                else if (activity.getCurrentFocus() != null) activity.getCurrentFocus().clearFocus();
                scroll.scrollTo(0, scrollBefore);
            });
            awaitFrame();
        }
    }

    private ListView findPopupList(int itemCount) {
        ListView[] found = new ListView[1];
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                ListView list = findView(root, ListView.class);
                if (list != null && list.isShown() && list.getAdapter() != null
                        && list.getAdapter().getCount() == itemCount) found[0] = list;
            }
        });
        return found[0];
    }

    private void capturePages(String name) throws Exception {
        View decor = activity.getWindow().getDecorView();
        ScrollView scroll = findView(decor, ScrollView.class);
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
        awaitFrame(activity.getWindow().getDecorView());
    }

    private void awaitFrame(View view) throws Exception {
        CountDownLatch drawn = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> view.postOnAnimation(() -> view.postOnAnimation(drawn::countDown)));
        assertTrue("Frame completed", drawn.await(5, TimeUnit.SECONDS));
    }

    private void saveDialog(AlertDialog dialog, String name) throws Exception {
        assertNotNull("Sample dialog is present", dialog);
        assertTrue("Sample dialog is showing", dialog.isShowing());
        assertNotNull(dialog.getWindow());
        View decor = dialog.getWindow().getDecorView();
        awaitFrame(decor);
        save(decor, name);
        saveScreen(name + "_window");
    }

    private void save(View view, String name) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            instrumentation.runOnMainSync(() -> view.draw(new Canvas(bitmap)));
            save(bitmap, name);
        } finally {
            bitmap.recycle();
        }
    }

    /** Compositor capture also preserves hardware outline clipping around dialogs. */
    private void saveScreen(String name) throws Exception {
        settleWindowCapture();
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull("Rendered screen is available", bitmap);
        try {
            save(bitmap, name);
        } finally {
            bitmap.recycle();
        }
    }

    private void settleWindowCapture() throws Exception {
        instrumentation.getUiAutomation().waitForIdle(500, 5000);
        // Window alpha animations can continue without accessibility events.
        float scale = android.provider.Settings.Global.getFloat(context.getContentResolver(),
                android.provider.Settings.Global.WINDOW_ANIMATION_SCALE, 1f);
        android.os.SystemClock.sleep(Math.min(2000, Math.max(0, Math.round(400 * scale))));
    }

    private void save(Bitmap bitmap, String name) throws Exception {
        File dir = new File(context.getExternalFilesDir(null), "gallery_matrix");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        try (FileOutputStream output = new FileOutputStream(new File(dir, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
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
        assertTrue("Normal text contrast >= 4.5:1 fg=#"
                        + Integer.toHexString(foreground) + " bg=#"
                        + Integer.toHexString(background),
                ColorUtils.calculateContrast(foreground, background) >= 4.5);
    }

    private static <T extends View> T findView(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = findView(group.getChildAt(i), type);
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
