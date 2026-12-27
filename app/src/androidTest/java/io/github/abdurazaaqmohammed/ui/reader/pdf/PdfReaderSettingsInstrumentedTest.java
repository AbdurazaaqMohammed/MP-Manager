package io.github.abdurazaaqmohammed.ui.reader.pdf;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfDocument;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.slider.Slider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.reader.pdf.PdfViewerActivity;
import io.github.abdurazaaqmohammed.ui.reader.pdf.PdfZoomImageView;

/** Real PDF, gestures and dialog actions; requires the isolated regression application. */
@SdkSuppress(minSdkVersion = 29)
public class PdfReaderSettingsInstrumentedTest {
    private static final String BRIGHTNESS = "pdf_reader_brightness";
    private static final String CONTRAST = "pdf_reader_contrast";
    private static final String FIT_PAGE = "pdf_reader_fit_page";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private SharedPreferences hints;
    private SharedPreferences packs;
    private Map<String, ?> prefsBefore;
    private Map<String, ?> hintsBefore;
    private Map<String, ?> packsBefore;
    private File fixture;
    private File font;
    private PdfViewerActivity activity;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        hints = context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        packs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        prefsBefore = new HashMap<>(prefs.getAll());
        hintsBefore = new HashMap<>(hints.getAll());
        packsBefore = new HashMap<>(packs.getAll());
        onMain(() -> {
            ThemePacks.deactivate(context);
            assertTrue(prefs.edit().putInt(BRIGHTNESS, 100).putInt(CONTRAST, 100)
                    .putBoolean(FIT_PAGE, false).putBoolean("pdf_night_mode_enabled", false)
                    .putBoolean("pdf_eye_protection_enabled", false)
                    .remove(AppFont.PREF_KEY).remove(ThemeRegistry.ACCENT_PREF_KEY)
                    .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY).commit());
            assertTrue(hints.edit().putBoolean(EditorLongPressHints.prefKey("pdf_viewer"), true).commit());
            AppFont.invalidate();
            ThemeRegistry.setCurrentId(context, BuiltInThemes.LIGHT_ID);
            return null;
        });
        fixture = File.createTempFile("pdf-reader-settings-", ".pdf", context.getCacheDir());
        writePdfFixture(1);
    }

    private void writePdfFixture(int pages) throws Exception {
        PdfDocument document = new PdfDocument();
        try (FileOutputStream output = new FileOutputStream(fixture)) {
            for (int index = 0; index < pages; index++) {
                int height = index == 0 ? 1200 : 600;
                PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(300, height, index + 1).create());
                page.getCanvas().drawColor(Color.WHITE);
                Paint paint = new Paint();
                paint.setColor(Color.DKGRAY);
                page.getCanvas().drawRect(30, 60, 270, height - 60, paint);
                document.finishPage(page);
            }
            document.writeTo(output);
        } finally {
            document.close();
        }
    }

    @After public void tearDown() {
        // Attempt every restoration even if finishing the host or restoring one store fails.
        Throwable failure = null;
        for (Runnable cleanup : new Runnable[]{
                this::closeHost,
                () -> restore(prefs, prefsBefore),
                () -> restore(hints, hintsBefore),
                () -> restore(packs, packsBefore),
                () -> {
                    ThemePacks.invalidateCachedSnapshot();
                    instrumentation.runOnMainSync(() -> {
                        AppFont.invalidate();
                        if (context != null) ThemeRegistry.reload(context);
                    });
                },
                () -> { if (fixture != null) assertTrue("Delete PDF fixture", fixture.delete()); },
                () -> { if (font != null) assertTrue("Delete font fixture", font.delete()); }
        }) {
            try {
                cleanup.run();
            } catch (Throwable error) {
                if (failure == null) failure = error;
                else failure.addSuppressed(error);
            }
        }
        if (failure != null) throw new AssertionError("PDF reader cleanup failed", failure);
    }

    @Test public void contrastAndBrightnessPreserveZoomPanAndRenderedPage() throws Exception {
        launch();
        PdfZoomImageView page = waitForPage();
        zoomAndPan(page);
        float[] before = onMain(() -> matrix(page));
        Drawable drawable = onMain(page::getDrawable);
        View dialog = openSettings();

        for (int value : new int[]{150, 99, 101, 50, 100}) {
            setSlider(dialog, R.string.pdf_settings_contrast, value);
            onMain(() -> {
                assertArrayEquals("Contrast preserves the complete zoom/pan matrix", before, matrix(page), 0.0001f);
                assertSame("Contrast reuses the rendered bitmap", drawable, page.getDrawable());
                assertTrue(page.getCurrentScale() > 1.05f);
                assertFalse("Panning keeps pager interception disabled",
                        ((ViewPager2) activity.findViewById(R.id.viewPager)).isUserInputEnabled());
                if (value == 100) {
                    assertNull("Default contrast removes the filter", page.getColorFilter());
                } else {
                    assertNotNull("Every non-default step applies contrast", page.getColorFilter());
                    ColorMatrix filter = new ColorMatrix();
                    ((ColorMatrixColorFilter) page.getColorFilter()).getColorMatrix(filter);
                    assertEquals(value / 100f, filter.getArray()[0], 0.0001f);
                }
                return null;
            });
            assertEquals(value, prefs.getInt(CONTRAST, -1));
        }
        setSlider(dialog, R.string.pdf_settings_brightness, 60);
        onMain(() -> {
            assertArrayEquals(before, matrix(page), 0.0001f);
            View overlay = activity.findViewById(R.id.brightnessOverlay);
            assertEquals(102, Color.alpha(((ColorDrawable) overlay.getBackground()).getColor()));
            assertFalse("Brightness does not intercept reading gestures", overlay.isClickable());
            return null;
        });
        click(dialog.findViewById(android.R.id.button1));
        assertArrayEquals("Done preserves reading position", before, onMain(() -> matrix(page)), 0.0001f);

        click(activity.findViewById(R.id.btnNightMode));
        dialog = openSettings();
        setSlider(dialog, R.string.pdf_settings_contrast, 125);
        onMain(() -> {
            assertArrayEquals("Night contrast also preserves zoom/pan", before, matrix(page), 0.0001f);
            ColorMatrix filter = new ColorMatrix();
            ((ColorMatrixColorFilter) page.getColorFilter()).getColorMatrix(filter);
            assertEquals("Contrast composes with inversion", -1.25f, filter.getArray()[0], 0.0001f);
            return null;
        });
        setSlider(dialog, R.string.pdf_settings_contrast, 100);
        onMain(() -> {
            assertTrue(page.isNightMode());
            assertNotNull("Default contrast retains night inversion", page.getColorFilter());
            assertArrayEquals(before, matrix(page), 0.0001f);
            return null;
        });
        click(dialog.findViewById(android.R.id.button1));
    }

    @Test public void actualFitTogglesResetZoomAndUnchangedFitPreservesIt() throws Exception {
        launch();
        PdfZoomImageView page = waitForPage();
        zoomAndPan(page);
        View dialog = openSettings();
        click(findText(dialog, context.getString(R.string.pdf_settings_fit_page)));
        assertTrue(prefs.getBoolean(FIT_PAGE, false));
        assertPageFits(page);
        click(dialog.findViewById(android.R.id.button1));

        zoomAndPan(page);
        float[] wholePageZoom = onMain(() -> matrix(page));
        // Exercise the view's public contract independently of RadioGroup's selected-item guard.
        instrumentation.runOnMainSync(() -> page.setFitPage(true));
        assertArrayEquals(wholePageZoom, onMain(() -> matrix(page)), 0.0001f);
        dialog = openSettings();
        click(findText(dialog, context.getString(R.string.pdf_settings_fit_page)));
        setSlider(dialog, R.string.pdf_settings_contrast, 125);
        assertArrayEquals("Selected fit and contrast preserve zoom in fit-page mode",
                wholePageZoom, onMain(() -> matrix(page)), 0.0001f);

        click(findText(dialog, context.getString(R.string.pdf_settings_fit_width)));
        assertFalse(prefs.getBoolean(FIT_PAGE, true));
        assertFitWidth(page);
        click(dialog.findViewById(android.R.id.button1));
        zoomAndPan(page);
        float[] widthZoom = onMain(() -> matrix(page));
        instrumentation.runOnMainSync(() -> page.setFitPage(false));
        assertArrayEquals(widthZoom, onMain(() -> matrix(page)), 0.0001f);
        dialog = openSettings();
        click(dialog.findViewById(android.R.id.button3));
        assertArrayEquals("Resetting colors with fit-width unchanged preserves zoom/pan",
                widthZoom, onMain(() -> matrix(page)), 0.0001f);
    }

    @Test public void liveSettingsPersistAcrossBackRecreationAndReset() throws Exception {
        launch();
        waitForPage();
        View dialog = openSettings();
        setSlider(dialog, R.string.pdf_settings_brightness, 20);
        setSlider(dialog, R.string.pdf_settings_contrast, 150);
        click(findText(dialog, context.getString(R.string.pdf_settings_fit_page)));
        // This dialog applies changes live; Back retains them, like Done.
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
        assertEquals(20, prefs.getInt(BRIGHTNESS, -1));
        assertEquals(150, prefs.getInt(CONTRAST, -1));
        assertTrue(prefs.getBoolean(FIT_PAGE, false));
        recreate();
        PdfZoomImageView restoredPage = waitForPage();
        assertPageFits(restoredPage);
        onMain(() -> {
            assertEquals(204, Color.alpha(((ColorDrawable) activity.findViewById(R.id.brightnessOverlay)
                    .getBackground()).getColor()));
            assertNotNull("Restored page receives contrast", restoredPage.getColorFilter());
            return null;
        });
        dialog = openSettings();
        View currentDialog = dialog;
        onMain(() -> {
            assertEquals(20f, slider(currentDialog, R.string.pdf_settings_brightness).getValue(), 0f);
            assertEquals(150f, slider(currentDialog, R.string.pdf_settings_contrast).getValue(), 0f);
            assertTrue(((MaterialRadioButton) findText(currentDialog,
                    context.getString(R.string.pdf_settings_fit_page))).isChecked());
            return null;
        });
        click(dialog.findViewById(android.R.id.button3));
        assertEquals(100, prefs.getInt(BRIGHTNESS, -1));
        assertEquals(100, prefs.getInt(CONTRAST, -1));
        assertFalse(prefs.getBoolean(FIT_PAGE, true));
        assertFitWidth(restoredPage);
        onMain(() -> {
            assertEquals(0, Color.alpha(((ColorDrawable) activity.findViewById(R.id.brightnessOverlay)
                    .getBackground()).getColor()));
            assertNull(restoredPage.getColorFilter());
            return null;
        });
    }

    @Test public void cachedPageRefreshesContrastAndFitWithoutLosingUnchangedFitZoom() throws Exception {
        writePdfFixture(3);
        launch();
        PdfZoomImageView firstPage = waitForPage();
        zoomAndPan(firstPage);
        float[] before = onMain(() -> matrix(firstPage));
        ViewPager2 pager = activity.findViewById(R.id.viewPager);
        onMain(() -> {
            ((RecyclerView) pager.getChildAt(0)).setItemViewCacheSize(4);
            pager.setOffscreenPageLimit(1);
            pager.setCurrentItem(2, false);
            return null;
        });
        waitForPage(2);
        instrumentation.waitForIdleSync();
        assertFalse("First page is detached in the pager cache", onMain(firstPage::isAttachedToWindow));
        View dialog = openSettings();
        setSlider(dialog, R.string.pdf_settings_contrast, 150);
        click(dialog.findViewById(android.R.id.button1));
        onMain(() -> { pager.setCurrentItem(0, false); return null; });
        PdfZoomImageView returned = waitForPage();
        onMain(() -> {
            assertSame("The bound page returns from RecyclerView's cache", firstPage, returned);
            assertArrayEquals("Cached-page contrast refresh preserves zoom and pan", before, matrix(returned), 0.0001f);
            ColorMatrix filter = new ColorMatrix();
            assertNotNull(returned.getColorFilter());
            ((ColorMatrixColorFilter) returned.getColorFilter()).getColorMatrix(filter);
            assertEquals(1.5f, filter.getArray()[0], 0.0001f);
            assertFalse("Returning to a zoomed page keeps panning enabled", pager.isUserInputEnabled());
            return null;
        });

        onMain(() -> { pager.setCurrentItem(2, false); return null; });
        waitForPage(2);
        dialog = openSettings();
        click(findText(dialog, context.getString(R.string.pdf_settings_fit_page)));
        click(dialog.findViewById(android.R.id.button1));
        onMain(() -> { pager.setCurrentItem(0, false); return null; });
        PdfZoomImageView fittedReturn = waitForPage();
        assertSame(firstPage, fittedReturn);
        assertPageFits(fittedReturn);
    }

    @Test public void boundedStoredValuesAndThemedDialogUseSharedControlsAndAppFont() throws Exception {
        font = File.createTempFile("pdf-reader-font-", ".ttf", context.getCacheDir());
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(font)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        }
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID}) {
            onMain(() -> {
                assertTrue(prefs.edit().putInt(BRIGHTNESS, -10).putInt(CONTRAST, 500)
                        .putString(AppFont.PREF_KEY, font.getAbsolutePath()).commit());
                AppFont.invalidate();
                ThemeRegistry.setCurrentId(context, theme);
                return null;
            });
            launch();
            waitForPage();
            View dialog = openSettings();
            onMain(() -> {
                assertNotNull("Dialog content scrolls in shorter windows", find(dialog, ScrollView.class));
                Slider brightness = slider(dialog, R.string.pdf_settings_brightness);
                Slider contrast = slider(dialog, R.string.pdf_settings_contrast);
                assertEquals(20f, brightness.getValue(), 0f);
                assertEquals(150f, contrast.getValue(), 0f);
                for (Slider control : new Slider[]{brightness, contrast}) {
                    assertEquals(1f, control.getStepSize(), 0f);
                    assertTrue(control.getHeight() >= dp(48));
                    TextView label = labelFor(dialog, control.getId());
                    assertNotNull("Slider has a visible associated label", label);
                    assertEquals(MaterialColors.getColor(label.getContext(),
                            com.google.android.material.R.attr.colorOnSurface, 0), label.getCurrentTextColor());
                    assertFont(label);
                }
                for (int text : new int[]{R.string.pdf_settings_fit_width, R.string.pdf_settings_fit_page}) {
                    TextView option = findText(dialog, context.getString(text));
                    assertTrue(option instanceof MaterialRadioButton);
                    assertTrue(option.getHeight() >= dp(48));
                    assertFont(option);
                }
                for (int id : new int[]{android.R.id.button1, android.R.id.button3}) {
                    Button action = dialog.findViewById(id);
                    assertNotNull(action);
                    assertTrue("Shared action keeps a 48dp target", action.getHeight() >= dp(48));
                    assertFont(action);
                }
                assertTrue(activity.findViewById(R.id.btnSettings).getWidth() >= dp(48));
                return null;
            });
            click(dialog.findViewById(android.R.id.button1));
            closeHost();
        }
    }

    @Test public void currentPageRestoredAcrossRecreation() throws Exception {
        writePdfFixture(3);
        launch();
        waitForPage(0);
        instrumentation.runOnMainSync(() ->
                ((ViewPager2) activity.findViewById(R.id.viewPager)).setCurrentItem(1, false));
        waitForPage(1);
        recreate();
        waitForPage(1);
        onMain(() -> {
            assertEquals("Page restored after recreation", 1,
                    ((ViewPager2) activity.findViewById(R.id.viewPager)).getCurrentItem());
            return null;
        });
    }

    private void launch() {
        activity = (PdfViewerActivity) instrumentation.startActivitySync(new Intent(context, PdfViewerActivity.class)
                .putExtra(PdfViewerActivity.EXTRA_FILE_PATH, fixture.getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void recreate() {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(PdfViewerActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(activity::recreate);
            activity = (PdfViewerActivity) instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("PDF viewer recreated", activity);
            instrumentation.waitForIdleSync();
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private void closeHost() {
        PdfViewerActivity closing = activity;
        if (closing != null && !closing.isDestroyed()) {
            instrumentation.runOnMainSync(closing::finish);
            instrumentation.waitForIdleSync();
        }
        activity = null;
    }

    private PdfZoomImageView waitForPage() throws Exception {
        return waitForPage(0);
    }

    private PdfZoomImageView waitForPage(int position) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        do {
            PdfZoomImageView page = onMain(() -> {
                RecyclerView rv = (RecyclerView) ((ViewPager2) activity.findViewById(R.id.viewPager)).getChildAt(0);
                RecyclerView.ViewHolder holder = rv.findViewHolderForAdapterPosition(position);
                PdfZoomImageView candidate = holder == null ? null : holder.itemView.findViewById(R.id.pageImageView);
                // Binding sets a null-bitmap placeholder (intrinsic -1) while the async render
                // is pending, so also require a real bitmap size before calling the page ready.
                return candidate != null && candidate.getDrawable() != null && candidate.getWidth() > 0
                        && candidate.getHeight() > 0 && candidate.getDrawable().getIntrinsicWidth() > 0
                        && candidate.getDrawable().getIntrinsicHeight() > 0 ? candidate : null;
            });
            if (page != null) return page;
            Thread.sleep(50);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("Rendered PDF page did not become ready");
    }

    private View openSettings() throws Exception {
        click(activity.findViewById(R.id.btnSettings));
        return onMain(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (owner(root) == activity && root.findViewById(android.R.id.button1) != null
                        && find(root, Slider.class) != null) return root;
            }
            throw new AssertionError("Reading settings dialog not found");
        });
    }

    private void setSlider(View dialog, int label, int value) throws Exception {
        onMain(() -> {
            Slider control = slider(dialog, label);
            Bundle arguments = new Bundle();
            arguments.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, value);
            assertNotNull("Material slider exposes its thumb", control.getAccessibilityNodeProvider());
            assertTrue("Adjust the actual slider as a user", control.getAccessibilityNodeProvider().performAction(
                    0, AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(), arguments));
            assertEquals((float) value, control.getValue(), 0f);
            return null;
        });
        instrumentation.waitForIdleSync();
    }

    private Slider slider(View root, int label) {
        Slider result = findSlider(root, context.getString(label));
        assertNotNull("Slider: " + context.getString(label), result);
        return result;
    }

    private void click(View view) throws Exception {
        assertNotNull("Action present", view);
        onMain(() -> {
            if (!view.performClick()) tap(view);
            return null;
        });
        instrumentation.waitForIdleSync();
    }

    private static void tap(View view) {
        float x = view.getWidth() / 2f;
        float y = view.getHeight() / 2f;
        long start = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent.PointerProperties[] properties = {new MotionEvent.PointerProperties()};
            properties[0].id = 0;
            properties[0].toolType = MotionEvent.TOOL_TYPE_FINGER;
            MotionEvent.PointerCoords[] coordinates = {new MotionEvent.PointerCoords()};
            coordinates[0].x = x;
            coordinates[0].y = y;
            coordinates[0].pressure = 1;
            coordinates[0].size = 1;
            MotionEvent event = MotionEvent.obtain(start, action == MotionEvent.ACTION_DOWN ? start : start + 100,
                    action, 1, properties, coordinates,
                    0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
            try {
                view.dispatchTouchEvent(event);
            } finally {
                event.recycle();
            }
        }
    }

    private void zoomAndPan(PdfZoomImageView page) throws Exception {
        onMain(() -> {
            float x = page.getWidth() / 2f;
            float y = page.getHeight() / 2f;
            float initialSpan = Math.max(dp(40), page.getWidth() / 6f);
            float finalSpan = initialSpan * 2.8f;
            long start = SystemClock.uptimeMillis();
            touch(page, start, start, MotionEvent.ACTION_DOWN, x - initialSpan, y);
            touch(page, start, start + 10, MotionEvent.ACTION_POINTER_DOWN
                    | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), x - initialSpan, y, x + initialSpan, y);
            for (int step = 1; step <= 6; step++) {
                float span = initialSpan + (finalSpan - initialSpan) * step / 6f;
                touch(page, start, start + 10 + step * 10, MotionEvent.ACTION_MOVE, x - span, y, x + span, y);
            }
            touch(page, start, start + 80, MotionEvent.ACTION_POINTER_UP
                    | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), x - finalSpan, y, x + finalSpan, y);
            touch(page, start, start + 90, MotionEvent.ACTION_UP, x - finalSpan, y);
            assertTrue("Pinch zoomed the real page", page.getCurrentScale() > 1.05f);
            float[] zoomed = matrix(page);
            touch(page, start + 100, start + 100, MotionEvent.ACTION_DOWN, x, y);
            touch(page, start + 100, start + 120, MotionEvent.ACTION_MOVE, x - 35, y - 70);
            touch(page, start + 100, start + 140, MotionEvent.ACTION_UP, x - 35, y - 70);
            float[] panned = matrix(page);
            assertTrue("Drag moved the zoomed page", Math.abs(zoomed[Matrix.MTRANS_X] - panned[Matrix.MTRANS_X]) > 1f
                    || Math.abs(zoomed[Matrix.MTRANS_Y] - panned[Matrix.MTRANS_Y]) > 1f);
            return null;
        });
    }

    private static void touch(PdfZoomImageView page, long down, long time, int action, float... xy) {
        int count = xy.length / 2;
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coordinates = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            properties[i] = new MotionEvent.PointerProperties();
            properties[i].id = i;
            properties[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coordinates[i] = new MotionEvent.PointerCoords();
            coordinates[i].x = xy[i * 2];
            coordinates[i].y = xy[i * 2 + 1];
            coordinates[i].pressure = 1;
            coordinates[i].size = 1;
        }
        MotionEvent event = MotionEvent.obtain(down, time, action, count, properties, coordinates,
                0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        try {
            page.onTouchEvent(event);
        } finally {
            event.recycle();
        }
    }

    private void assertPageFits(PdfZoomImageView page) throws Exception {
        onMain(() -> {
            assertEquals("Fit toggle resets user zoom", 1f, page.getCurrentScale(), 0.0001f);
            RectF bounds = pageBounds(page);
            assertTrue(bounds.left >= -1 && bounds.top >= -1);
            assertTrue(bounds.right <= page.getWidth() + 1 && bounds.bottom <= page.getHeight() + 1);
            assertEquals(page.getWidth() / 2f, bounds.centerX(), 1f);
            assertEquals(page.getHeight() / 2f, bounds.centerY(), 1f);
            assertTrue("Fit toggle reenables page swiping",
                    ((ViewPager2) activity.findViewById(R.id.viewPager)).isUserInputEnabled());
            return null;
        });
    }

    private void assertFitWidth(PdfZoomImageView page) throws Exception {
        onMain(() -> {
            assertEquals(1f, page.getCurrentScale(), 0.0001f);
            RectF bounds = pageBounds(page);
            assertEquals((float) page.getWidth(), bounds.width(), 1f);
            assertTrue("Tall fixture remains vertically pannable", bounds.height() > page.getHeight());
            assertEquals(0f, bounds.top, 1f);
            return null;
        });
    }

    private static RectF pageBounds(PdfZoomImageView page) {
        Drawable drawable = page.getDrawable();
        RectF bounds = new RectF(0, 0, drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight());
        page.getImageMatrix().mapRect(bounds);
        return bounds;
    }

    private static float[] matrix(PdfZoomImageView page) {
        float[] values = new float[9];
        page.getImageMatrix().getValues(values);
        return values;
    }

    private void assertFont(TextView view) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Configured app font is available", font);
        assertEquals(Typeface.create(font, view.getTypeface().getStyle()), view.getTypeface());
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private <T> T onMain(Callable<T> action) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try { result.set(action.call()); }
            catch (Throwable error) { failure.set(error); }
        });
        if (failure.get() instanceof Exception) throw (Exception) failure.get();
        if (failure.get() instanceof Error) throw (Error) failure.get();
        return result.get();
    }

    private static Activity owner(View view) {
        Context current = view.getContext();
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    private static TextView findText(View root, String text) {
        if (root instanceof TextView view && text.contentEquals(view.getText())) return view;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView labelFor(View root, int id) {
        if (root instanceof TextView view && view.getLabelFor() == id) return view;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = labelFor(group.getChildAt(i), id);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Slider findSlider(View root, String label) {
        if (root instanceof Slider slider && label.contentEquals(slider.getContentDescription())) return slider;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                Slider found = findSlider(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> T find(View root, Class<T> type) {
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        if (preferences == null || snapshot == null) return;
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked") Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Restore preferences", edit.commit());
    }
}
