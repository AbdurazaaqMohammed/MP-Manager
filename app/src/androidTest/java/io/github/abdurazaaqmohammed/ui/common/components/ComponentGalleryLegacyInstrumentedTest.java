package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.*;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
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

    private void save(String name, boolean window) throws Exception {
        Bitmap bitmap;
        if (window) {
            // Wait for accessibility/window events to settle before asking the
            // compositor for dialog outlines, including on slow legacy images.
            instrumentation.getUiAutomation().waitForIdle(200, 5000);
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
