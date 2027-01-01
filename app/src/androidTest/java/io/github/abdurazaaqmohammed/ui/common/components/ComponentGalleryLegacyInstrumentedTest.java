package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ScrollView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/** Minimum-SDK-safe review: no WindowInspector, LocaleList or palette-loader requirement. */
public class ComponentGalleryLegacyInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private String savedTheme;
    private ComponentGalleryActivity activity;

    @Test
    public void legacyAccentFallbackKeepsFieldsAndBlackSurfaceReadable() throws Exception {
        android.content.SharedPreferences prefs = androidx.preference.PreferenceManager
                .getDefaultSharedPreferences(instrumentation.getTargetContext());
        String accent = prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null);
        boolean hadCustom = prefs.contains(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY);
        int custom = prefs.getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0);
        try {
            for (boolean customAccent : new boolean[]{false, true}) {
                close();
                prefs.edit().putString(ThemeRegistry.ACCENT_PREF_KEY, customAccent ? "custom" : "preset:Red")
                        .putInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0xFF00695C).commit();
                Configuration review = new Configuration();
                review.fontScale = 1.3f;
                review.setLocale(new Locale("ar"));
                instrumentation.runOnMainSync(() -> {
                    ComponentGalleryActivity.setReviewConfiguration(review);
                    ThemeRegistry.setCurrentId(context, customAccent ? BuiltInThemes.BLACK_ID : BuiltInThemes.LIGHT_ID);
                });
                activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                        new Intent(context, ComponentGalleryActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                awaitFrame();
                int surface = MaterialColors.getColor(activity,
                        com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
                TextInputLayout field = (TextInputLayout) activity.findTagged("gallery_name");
                assertTrue("Accented field value is readable", ColorUtils.calculateContrast(
                        field.getEditText().getCurrentTextColor(), surface) >= 4.5);
                if (customAccent) assertEquals("Fallback accent preserves black", Color.BLACK, surface);
                int primary = MaterialColors.getColor(activity,
                        com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
                int expectedPrimary = android.os.Build.VERSION.SDK_INT < 30
                        ? (customAccent ? 0xFF00897B : 0xFFC62828)
                        : new com.google.android.material.color.utilities.MaterialDynamicColors().primary().getArgb(
                                new com.google.android.material.color.utilities.SchemeTonalSpot(
                                        com.google.android.material.color.utilities.Hct.fromInt(
                                                customAccent ? 0xFF00695C : 0xFFB3261E),
                                        ThemeRegistry.isDarkTheme(activity), 0.0));
                assertEquals("User accent reaches the gallery through the platform's palette path",
                        expectedPrimary, primary);
                assertEquals("Field inherits the accent", primary, MaterialColors.getColor(
                        field.getContext(), com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT));
                capturePages(customAccent ? "custom_black" : "preset_red");
                reviewOverlays(customAccent ? "custom_black" : "preset_red");
            }
        } finally {
            close();
            android.content.SharedPreferences.Editor editor = prefs.edit()
                    .putString(ThemeRegistry.ACCENT_PREF_KEY, accent);
            if (hadCustom) editor.putInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, custom);
            else editor.remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY);
            editor.commit();
        }
    }

    @Before
    public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
    }

    @After
    public void tearDown() {
        close();
        instrumentation.runOnMainSync(() -> {
            ComponentGalleryActivity.setReviewConfiguration(null);
            if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
        });
        instrumentation.waitForIdleSync();
    }

    @Test
    public void builtInThemesSupportScopedRtlLargeFontsAndRecreation() throws Exception {
        Configuration applicationBefore = new Configuration(context.getResources().getConfiguration());
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            close();
            Configuration review = new Configuration();
            review.fontScale = 1.3f;
            review.setLocale(new Locale("ar"));
            instrumentation.runOnMainSync(() -> {
                ThemeRegistry.setCurrentId(context, theme);
                ComponentGalleryActivity.setReviewConfiguration(review);
            });
            activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                    new Intent(context, ComponentGalleryActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            awaitFrame();
            assertEquals(1.3f, activity.getResources().getConfiguration().fontScale, .01f);
            assertEquals(View.LAYOUT_DIRECTION_RTL,
                    activity.getWindow().getDecorView().getLayoutDirection());
            assertEquals("ar", activity.getResources().getConfiguration().locale.getLanguage());
            assertEquals("Fixture must leave application font scale alone", applicationBefore.fontScale,
                    context.getResources().getConfiguration().fontScale, .01f);
            assertEquals("Fixture must leave application locale alone", applicationBefore.locale,
                    context.getResources().getConfiguration().locale);

            int surface = MaterialColors.getColor(activity,
                    com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
            int text = MaterialColors.getColor(activity,
                    com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
            assertTrue("Text remains readable", ColorUtils.calculateContrast(text, surface) >= 4.5);
            if (BuiltInThemes.BLACK_ID.equals(theme)) assertEquals(Color.BLACK, surface);
            if (android.os.Build.VERSION.SDK_INT <= 27 && BuiltInThemes.LIGHT_ID.equals(theme)) {
                int navigation = activity.getWindow().getNavigationBarColor();
                if (android.os.Build.VERSION.SDK_INT < 27) {
                    assertTrue("Legacy navigation bar keeps white system buttons readable",
                            ColorUtils.calculateContrast(Color.WHITE, navigation) >= 4.5);
                    if (android.os.Build.VERSION.SDK_INT >= 26) {
                        assertEquals("Dark legacy bar must retain white navigation icons", 0,
                                activity.getWindow().getDecorView().getSystemUiVisibility()
                                        & View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
                    }
                } else {
                    assertEquals("API 27 uses the light surface behind dark navigation icons", surface, navigation);
                    assertTrue("API 27 enables dark navigation icons", (activity.getWindow().getDecorView()
                            .getSystemUiVisibility() & View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) != 0);
                }
            }

            TextInputLayout name = (TextInputLayout) activity.findTagged("gallery_name");
            instrumentation.runOnMainSync(() -> name.getEditText().setText("Legacy draft"));
            capturePages(theme);
            instrumentation.runOnMainSync(activity::showInputSample);
            awaitFrame();
            AlertDialog dialog = activity.lastDialog();
            assertTrue(dialog.isShowing());
            TextInputLayout input = dialog.getWindow().getDecorView()
                    .findViewWithTag("gallery_dialog_field");
            assertNotNull(input);
            assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, input.getBoxBackgroundMode());
            int minimumTarget = Math.round(48 * activity.getResources().getDisplayMetrics().density);
            for (int action : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE}) {
                View button = dialog.getButton(action);
                assertTrue("Dialog action height meets 48dp touch target: " + button.getHeight(),
                        button.getHeight() >= minimumTarget);
                assertTrue("Dialog action width meets 48dp touch target: " + button.getWidth(),
                        button.getWidth() >= minimumTarget);
            }
            save(theme + "_input", true);
            instrumentation.runOnMainSync(dialog::cancel);
            instrumentation.waitForIdleSync();
            reviewOverlays(theme);

            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                    ComponentGalleryActivity.class.getName(), null, false);
            try {
                instrumentation.runOnMainSync(activity::recreate);
                activity = (ComponentGalleryActivity) monitor.waitForActivityWithTimeout(5000);
                assertNotNull("Recreation completes", activity);
                awaitFrame();
                assertEquals("Legacy draft", activity.captureState().getString("name"));
                assertEquals(1.3f, activity.getResources().getConfiguration().fontScale, .01f);
                assertEquals(View.LAYOUT_DIRECTION_RTL,
                        activity.getWindow().getDecorView().getLayoutDirection());
            } finally {
                instrumentation.removeMonitor(monitor);
            }
        }
    }

    private void capturePages(String theme) throws Exception {
        ScrollView scroll = findScroll(activity.getWindow().getDecorView());
        assertNotNull(scroll);
        int page = 0;
        while (true) {
            save(theme + "_page" + page++, false);
            int before = scroll.getScrollY();
            instrumentation.runOnMainSync(() -> scroll.scrollBy(0, Math.max(1, scroll.getHeight() * 4 / 5)));
            awaitFrame();
            if (before == scroll.getScrollY()) break;
            assertTrue("Scrolling terminates", page < 40);
        }
    }

    /** Uses the public accessibility window tree, including below WindowInspector's API 29 floor. */
    private void reviewOverlays(String theme) throws Exception {
        String draft = activity.captureState().getString("name");
        for (int sample : new int[]{0, 2, 3, 4}) {
            instrumentation.runOnMainSync(() -> activity.findTagged("gallery_dialogs").performClick());
            awaitFrame();
            AlertDialog picker = activity.lastDialog();
            instrumentation.runOnMainSync(() -> picker.getListView().performItemClick(
                    picker.getListView().getChildAt(sample), sample,
                    picker.getListView().getAdapter().getItemId(sample)));
            awaitFrame();
            AlertDialog overlay = activity.lastDialog();
            assertTrue("Sample opens: " + sample, overlay.isShowing());
            save(theme + "_overlay_" + sample, true);
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            instrumentation.waitForIdleSync();
            assertFalse("Back dismisses dummy sample: " + sample, overlay.isShowing());
            assertEquals("Overlay cancellation preserves draft", draft,
                    activity.captureState().getString("name"));
        }
        View popup = activity.findTagged("gallery_popup");
        instrumentation.runOnMainSync(() -> popup.requestRectangleOnScreen(
                new android.graphics.Rect(0, 0, popup.getWidth(), popup.getHeight()), true));
        awaitFrame();
        instrumentation.runOnMainSync(popup::performClick);
        awaitFrame();
        instrumentation.getUiAutomation().waitForIdle(200, 5000);
        AccessibilityNodeInfo root = instrumentation.getUiAutomation().getRootInActiveWindow();
        assertNotNull("Popup accessibility window", root);
        java.util.List<AccessibilityNodeInfo> items = root.findAccessibilityNodeInfosByText("Copy dummy state");
        assertFalse("Popup exposes its action on legacy APIs", items.isEmpty());
        save(theme + "_popup", true);
        AccessibilityNodeInfo action = items.get(0);
        while (action != null && !action.isClickable()) action = action.getParent();
        assertNotNull("Popup action is actionable", action);
        assertTrue("Accessibility click selects the real popup row",
                action.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        instrumentation.waitForIdleSync();
        awaitFrame();
        assertEquals("Popup selection preserves draft", draft, activity.captureState().getString("name"));
    }

    private void save(String name, boolean window) throws Exception {
        Bitmap bitmap;
        if (window) {
            // Wait for accessibility/window events to settle before asking the
            // compositor for dialog outlines, including on slow legacy images.
            instrumentation.getUiAutomation().waitForIdle(500, 5000);
            // Window alpha animations can continue without accessibility events.
            // Wait for the platform's configured transition duration before capture.
            float scale = android.provider.Settings.Global.getFloat(context.getContentResolver(),
                    android.provider.Settings.Global.WINDOW_ANIMATION_SCALE, 1f);
            android.os.SystemClock.sleep(Math.min(2000, Math.round(400 * scale)));
            bitmap = instrumentation.getUiAutomation().takeScreenshot();
            assertNotNull("Compositor screenshot available", bitmap);
        } else {
            // Capture the current scroll position synchronously. Legacy
            // compositors can otherwise return the preceding page's frame.
            View decor = activity.getWindow().getDecorView();
            bitmap = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
            Bitmap page = bitmap;
            instrumentation.runOnMainSync(() -> decor.draw(new Canvas(page)));
        }
        File directory = new File(context.getExternalFilesDir(null), "gallery_legacy");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        try (FileOutputStream output = new FileOutputStream(new File(directory, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            bitmap.recycle();
        }
    }

    private void awaitFrame() throws Exception {
        CountDownLatch drawn = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.getWindow().getDecorView()
                .postOnAnimation(() -> activity.getWindow().getDecorView().postOnAnimation(drawn::countDown)));
        assertTrue("Frame completed", drawn.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

    private void close() {
        if (activity == null) return;
        instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
        activity = null;
    }

    private static ScrollView findScroll(View view) {
        if (view instanceof ScrollView) return (ScrollView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView result = findScroll(group.getChildAt(i));
                if (result != null) return result;
            }
        }
        return null;
    }
}
