package io.github.abdurazaaqmohammed.ui.viewer.image;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.slider.Slider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.LocalThemes;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Image-viewer comic (reading) mode (§8.68/§8.101): the header toggle meets
 * 48dp in every built-in theme, swaps its accessible label and selected/alpha
 * state with the mode, persists across recreation, and restores the current
 * page. Screenshots are written to the isolated app's external files dir.
 * The tune dialog is covered by {@link #comicTuneDialogAcrossThemes()}; header
 * crowding at narrow widths is not covered.
 */
public class ImageViewerComicModeInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<File> fixtures = new ArrayList<>();
    private File fixtureDir;
    private String firstImage;
    private SharedPreferences viewerPrefs;
    private Boolean comicBefore;
    private String savedTheme;
    private String savedFontScale;
    private int min48Px;
    private ImageViewerActivity current;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);
        savedTheme = ThemeRegistry.getCurrentId(context);
        savedFontScale = shellRead("settings get system font_scale").trim();
        viewerPrefs = context.getSharedPreferences("image_viewer", Context.MODE_PRIVATE);
        comicBefore = viewerPrefs.contains("comic_mode")
                ? viewerPrefs.getBoolean("comic_mode", false) : null;

        fixtureDir = new File(context.getCacheDir(), "comic-mode-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        int[] colors = {Color.RED, Color.GREEN, Color.BLUE};
        for (int i = 0; i < colors.length; i++) {
            File image = new File(fixtureDir, "page" + i + ".png");
            Bitmap bitmap = Bitmap.createBitmap(80, 100, Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(colors[i]);
            try (FileOutputStream out = new FileOutputStream(image)) {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
            bitmap.recycle();
            fixtures.add(image);
            if (i == 0) firstImage = image.getAbsolutePath();
        }
        instrumentation.runOnMainSync(
                () -> viewerPrefs.edit().putBoolean("comic_mode", false).commit());
    }

    @After public void tearDown() {
        if (current != null && !current.isDestroyed()) {
            instrumentation.runOnMainSync(() -> current.finish());
            instrumentation.waitForIdleSync();
        }
        instrumentation.runOnMainSync(() -> {
            if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
            if (comicBefore == null) viewerPrefs.edit().remove("comic_mode").commit();
            else viewerPrefs.edit().putBoolean("comic_mode", comicBefore).commit();
        });
        for (File fixture : fixtures) fixture.delete();
        deleteDir(fixtureDir);
        // Always restore the system font scale changed by the §8.68 phase.
        String restore = (savedFontScale == null || savedFontScale.isEmpty()
                || "null".equals(savedFontScale)) ? "1.0" : savedFontScale;
        shellRead("settings put system font_scale " + restore);
    }

    @Test public void comicToggleAcrossThemesAndRecreation() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            verifyTheme(theme);
        }
        verifyLargeFont();
        verifyThemePack();
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void comicTuneDialogAcrossThemes() throws Exception {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        boolean hadFont = prefs.contains(AppFont.PREF_KEY);
        String fontBefore = prefs.getString(AppFont.PREF_KEY, "");
        Boolean fitHeightBefore = viewerPrefs.contains("comic_fit_height")
                ? viewerPrefs.getBoolean("comic_fit_height", false) : null;
        Integer spacingBefore = viewerPrefs.contains("comic_spacing_dp")
                ? viewerPrefs.getInt("comic_spacing_dp", 0) : null;
        File fontFile = new File(context.getCacheDir(), "comic-tune-font.ttf");
        try {
            try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
                Files.copy(input, fontFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            instrumentation.runOnMainSync(() -> {
                assertTrue("Custom app font preference saved", prefs.edit()
                        .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
                AppFont.invalidate();
            });

            for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                    BuiltInThemes.BLACK_ID}) {
                instrumentation.runOnMainSync(() -> {
                    assertTrue("Comic options reset for " + theme, viewerPrefs.edit()
                            .putBoolean("comic_mode", false)
                            .putBoolean("comic_fit_height", false)
                            .putInt("comic_spacing_dp", 8).commit());
                    ThemeRegistry.setCurrentId(context, theme);
                });
                current = launch();
                View button = pollButton(15_000);
                assertNotNull("Reading-mode button present in " + theme, button);
                instrumentation.runOnMainSync(button::performClick);
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(() -> {
                    assertTrue("Comic mode enabled", button.isSelected());
                    View options = current.findViewById(R.id.btnComicOptions);
                    assertNotNull("Comic tune button present", options);
                    assertTrue("Comic tune button shown", options.isShown());
                    assertTrue("Comic tune button click handled", options.performClick());
                });
                View dialog = pollDialogByTitle(context.getString(R.string.comic_options), 15_000);
                assertNotNull("Comic tune dialog shown in " + theme, dialog);

                AtomicReference<MaterialButton> fitWidth = new AtomicReference<>();
                AtomicReference<MaterialButton> fitHeight = new AtomicReference<>();
                AtomicReference<TextView> spacingLabel = new AtomicReference<>();
                AtomicReference<Slider> spacing = new AtomicReference<>();
                instrumentation.runOnMainSync(() -> {
                    assertEquals("Requested theme applied", theme,
                            ThemeRegistry.appliedBaseId(current));
                    assertTrue("Comic options have a scroll container", containsScrollView(dialog));
                    TextView hint = findTextViewByText(dialog,
                            context.getString(R.string.comic_options_hint));
                    assertNotNull("Comic options hint shown", hint);
                    assertAppFont(hint, "comic options hint");
                    TextView width = findTextViewByText(dialog,
                            context.getString(R.string.comic_fit_width));
                    TextView height = findTextViewByText(dialog,
                            context.getString(R.string.comic_fit_height));
                    assertTrue("Fit-width control is a Material button", width instanceof MaterialButton);
                    assertTrue("Fit-height control is a Material button", height instanceof MaterialButton);
                    fitWidth.set((MaterialButton) width);
                    fitHeight.set((MaterialButton) height);
                    assertTrue("Fit width initially checked", fitWidth.get().isChecked());
                    assertTrue("Fit height initially unchecked", !fitHeight.get().isChecked());
                    assertAppFont(fitWidth.get(), "fit-width button");
                    assertAppFont(fitHeight.get(), "fit-height button");
                    String label = context.getString(R.string.comic_spacing_value, 8);
                    spacingLabel.set(findTextViewByText(dialog, label));
                    assertNotNull("Spacing label shows initial value", spacingLabel.get());
                    assertAppFont(spacingLabel.get(), "spacing label");
                    spacing.set(findSliderByContentDescription(dialog, label));
                    assertNotNull("Spacing slider has the formatted accessible label", spacing.get());
                    assertEquals("Initial spacing", 8f, spacing.get().getValue(), 0f);
                    assertEquals("Spacing changes by one dp", 1f, spacing.get().getStepSize(), 0f);
                    assertTrue("Spacing label is associated with the slider",
                            spacing.get().getId() != View.NO_ID
                                    && spacingLabel.get().getLabelFor() == spacing.get().getId());
                    TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                    assertNotNull("Dialog title shown", title);
                    assertAppFont(title, "comic tune title");
                    TextView ok = dialog.findViewById(android.R.id.button1);
                    assertNotNull("OK action shown", ok);
                    assertAppFont(ok, "comic tune OK action");
                });
                waitHeightAtLeast(fitWidth.get(), min48Px);
                waitHeightAtLeast(fitHeight.get(), min48Px);
                waitHeightAtLeast(spacing.get(), min48Px);

                instrumentation.runOnMainSync(() -> {
                    Bundle arguments = new Bundle();
                    arguments.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 14f);
                    assertNotNull("Spacing slider exposes its thumb",
                            spacing.get().getAccessibilityNodeProvider());
                    assertTrue("Accessibility action adjusts spacing",
                            spacing.get().getAccessibilityNodeProvider().performAction(0,
                                    AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),
                                    arguments));
                });
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(() -> {
                    String label = context.getString(R.string.comic_spacing_value, 14);
                    assertEquals("Spacing slider updated", 14f, spacing.get().getValue(), 0f);
                    assertEquals("Spacing label updated", label,
                            spacingLabel.get().getText().toString());
                    assertEquals("Spacing accessible label updated", label,
                            spacing.get().getContentDescription().toString());
                    assertEquals("Spacing preference applied immediately", 14,
                            viewerPrefs.getInt("comic_spacing_dp", -1));
                    fitHeight.get().performClick();
                });
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(() -> {
                    assertTrue("Fit height checked after click", fitHeight.get().isChecked());
                    assertTrue("Fit-height preference applied immediately",
                            viewerPrefs.getBoolean("comic_fit_height", false));
                    View ok = dialog.findViewById(android.R.id.button1);
                    assertNotNull("OK action present", ok);
                    assertTrue("OK click handled", ok.performClick());
                });
                awaitDetached(dialog);
                finishCurrent();
            }
        } finally {
            try {
                if (current != null) finishCurrent();
            } finally {
                instrumentation.runOnMainSync(() -> {
                    SharedPreferences.Editor fontEditor = prefs.edit();
                    if (hadFont) fontEditor.putString(AppFont.PREF_KEY, fontBefore);
                    else fontEditor.remove(AppFont.PREF_KEY);
                    fontEditor.commit();
                    SharedPreferences.Editor viewerEditor = viewerPrefs.edit();
                    if (fitHeightBefore == null) viewerEditor.remove("comic_fit_height");
                    else viewerEditor.putBoolean("comic_fit_height", fitHeightBefore);
                    if (spacingBefore == null) viewerEditor.remove("comic_spacing_dp");
                    else viewerEditor.putInt("comic_spacing_dp", spacingBefore);
                    viewerEditor.commit();
                    AppFont.invalidate();
                });
                fontFile.delete();
            }
        }
    }

    private View pollDialogByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                if (current == null) return;
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (ownerActivity(root) != current || !root.isShown() || !root.isLaidOut()
                            || root == current.getWindow().peekDecorView()) continue;
                    TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                    if (candidate != null && title.contentEquals(candidate.getText())) {
                        found.set(root);
                        return;
                    }
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(100);
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity activity ? activity : null;
    }

    private static TextView findTextViewByText(View root, String text) {
        if (root instanceof TextView label && text.contentEquals(label.getText())) return label;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewByText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Slider findSliderByContentDescription(View root, String description) {
        if (root instanceof Slider slider && slider.getContentDescription() != null
                && description.contentEquals(slider.getContentDescription())) return slider;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                Slider found = findSliderByContentDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean containsScrollView(View root) {
        if (root instanceof ScrollView || root instanceof NestedScrollView) return true;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsScrollView(group.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private void assertAppFont(TextView view, String role) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private void waitHeightAtLeast(View view, int height) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        int[] measured = {0};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> measured[0] = view.getHeight());
            if (measured[0] >= height) return;
            Thread.sleep(100);
        }
        assertTrue("Control keeps a 48dp target, measured " + measured[0], measured[0] >= height);
    }

    private void awaitDetached(View root) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertTrue("Comic tune dialog dismissed", !attached[0]);
    }

    /**
     * Theme-pack verification (§8.68/§8.101 residue, §8.118): with a local
     * theme pack active, the viewer header (title `?attr/colorOnSurface`,
     * reading-mode button) resolves pack slot colors while keeping its
     * ≥48dp target and toggle behavior. Pack is deleted/deactivated in
     * {@code finally} so no state leaks into other suites.
     */
    private void verifyThemePack() throws Exception {
        final int packOnSurface = 0xFF69F0AE;
        LocalThemes.Draft draft = LocalThemes.newDraft("ComicPack", false);
        draft.colors.put("colorOnSurface", packOnSurface);
        String packId = LocalThemes.saveAndApply(context, draft);
        assertNotNull("Local pack saved+applied", packId);
        assertNotNull("Pack active", ThemePacks.active(context));
        try {
            instrumentation.runOnMainSync(() ->
                    ThemeRegistry.setCurrentId(context, BuiltInThemes.DARK_ID));
            current = launch();

            // Title text picks up the pack slot color (poll: palette
            // application happens during activity creation).
            long deadline = SystemClock.uptimeMillis() + 15_000;
            int titleColor = 0;
            while (SystemClock.uptimeMillis() < deadline) {
                AtomicReference<Integer> color = new AtomicReference<>(0);
                instrumentation.runOnMainSync(() -> {
                    TextView title = current.findViewById(R.id.titleText);
                    if (title != null) color.set(title.getCurrentTextColor());
                });
                titleColor = color.get();
                if (titleColor == packOnSurface) break;
                Thread.sleep(200);
            }
            assertEquals("Pack colorOnSurface reaches header title",
                    packOnSurface, titleColor);

            View button = pollButton(15_000);
            assertNotNull("Reading-mode button under pack", button);
            assertTrue("Button width >= 48dp under pack: " + button.getWidth(),
                    button.getWidth() >= min48Px);
            assertTrue("Button height >= 48dp under pack: " + button.getHeight(),
                    button.getHeight() >= min48Px);
            assertEquals("Starts paged under pack",
                    context.getString(R.string.reading_mode_paged),
                    button.getContentDescription().toString());
            capture("themepack", button);

            instrumentation.runOnMainSync(button::performClick);
            instrumentation.waitForIdleSync();
            assertEquals("Comic label under pack after tap",
                    context.getString(R.string.reading_mode_comic),
                    button.getContentDescription().toString());
            assertTrue("Comic state under pack", button.isSelected());
        } finally {
            if (current != null) finishCurrent();
            try {
                LocalThemes.delete(context, packId);
            } catch (Exception ignored) {
            }
            ThemePacks.deactivate(context);
            instrumentation.runOnMainSync(() ->
                    viewerPrefs.edit().putBoolean("comic_mode", false).commit());
            instrumentation.waitForIdleSync();
        }
    }

    /**
     * Large-font verification (§8.68/§8.101 residue, §8.117): at system
     * font scale 1.3 the reading-mode header target stays ≥48dp and the
     * toggle still flips labels/state; settled capture reviewed.
     */
    private void verifyLargeFont() throws Exception {
        shellRead("settings put system font_scale 1.3");
        try {
            instrumentation.runOnMainSync(() ->
                    ThemeRegistry.setCurrentId(context, BuiltInThemes.DARK_ID));
            current = launch();
            long deadline = SystemClock.uptimeMillis() + 15_000;
            float fontScale = 0f;
            while (SystemClock.uptimeMillis() < deadline) {
                AtomicReference<Float> scale = new AtomicReference<>(0f);
                instrumentation.runOnMainSync(() -> {
                    android.util.DisplayMetrics dm =
                            current.getResources().getDisplayMetrics();
                    scale.set(dm.scaledDensity / dm.density);
                });
                fontScale = scale.get();
                if (fontScale >= 1.29f) break;
                Thread.sleep(200);
            }
            assertTrue("Activity picked up font scale 1.3, got " + fontScale,
                    fontScale >= 1.29f);

            View button = pollButton(15_000);
            assertNotNull("Reading-mode button at font scale 1.3", button);
            assertTrue("Button width >= 48dp at 1.3x: " + button.getWidth(),
                    button.getWidth() >= min48Px);
            assertTrue("Button height >= 48dp at 1.3x: " + button.getHeight(),
                    button.getHeight() >= min48Px);
            assertEquals("Starts paged at 1.3x",
                    context.getString(R.string.reading_mode_paged),
                    button.getContentDescription().toString());
            capture("largefont", button);

            instrumentation.runOnMainSync(button::performClick);
            instrumentation.waitForIdleSync();
            assertEquals("Comic label at 1.3x after tap",
                    context.getString(R.string.reading_mode_comic),
                    button.getContentDescription().toString());
            assertTrue("Comic state at 1.3x", button.isSelected());
        } finally {
            if (current != null) finishCurrent();
            instrumentation.runOnMainSync(() ->
                    viewerPrefs.edit().putBoolean("comic_mode", false).commit());
            String restore = (savedFontScale == null || savedFontScale.isEmpty()
                    || "null".equals(savedFontScale)) ? "1.0" : savedFontScale;
            shellRead("settings put system font_scale " + restore);
            instrumentation.waitForIdleSync();
        }
    }

    private String shellRead(String command) {
        try (android.os.ParcelFileDescriptor descriptor =
                     instrumentation.getUiAutomation().executeShellCommand(command);
             java.io.InputStream input =
                     new android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toString(java.nio.charset.StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            throw new AssertionError("shell command failed: " + command, e);
        }
    }

    private void verifyTheme(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        current = launch();
        View button = pollButton(15_000);
        assertNotNull("Reading-mode button present in " + theme, button);
        assertTrue("Button width >= 48dp in " + theme + ": " + button.getWidth(),
                button.getWidth() >= min48Px);
        assertTrue("Button height >= 48dp in " + theme + ": " + button.getHeight(),
                button.getHeight() >= min48Px);
        assertEquals("Starts in paged mode (" + theme + ")",
                context.getString(R.string.reading_mode_paged),
                button.getContentDescription().toString());
        assertTrue("Paged state unselected", !button.isSelected());
        assertEquals("Paged alpha", 0.55f, button.getAlpha(), 0.001f);

        // Accessible-node semantics (TalkBack label source).
        AtomicReference<AccessibilityNodeInfo> node = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> node.set(button.createAccessibilityNodeInfo()));
        assertEquals(context.getString(R.string.reading_mode_paged),
                node.get().getContentDescription().toString());
        assertTrue("Button clickable for assistive services", node.get().isClickable());

        capture(theme, button);

        // Enable comic mode: label/selected/alpha/layout all follow.
        instrumentation.runOnMainSync(button::performClick);
        instrumentation.waitForIdleSync();
        assertEquals("Comic label after toggle",
                context.getString(R.string.reading_mode_comic),
                button.getContentDescription().toString());
        assertTrue("Comic state selected", button.isSelected());
        assertEquals("Comic alpha", 1f, button.getAlpha(), 0.001f);
        assertTrue("Comic pref persisted", viewerPrefs.getBoolean("comic_mode", false));
        RecyclerView pager = current.findViewById(R.id.pager);
        assertEquals("Comic layout is vertical",
                RecyclerView.VERTICAL,
                ((androidx.recyclerview.widget.LinearLayoutManager) pager.getLayoutManager())
                        .getOrientation());

        if (BuiltInThemes.LIGHT_ID.equals(theme)) {
            verifyComicPageSurvivesRecreation(pager);
        } else {
            // Toggle back to paged for the next theme's clean start.
            instrumentation.runOnMainSync(button::performClick);
            instrumentation.waitForIdleSync();
            assertEquals("Paged label restored",
                    context.getString(R.string.reading_mode_paged),
                    button.getContentDescription().toString());
            assertEquals("Paged layout is horizontal",
                    RecyclerView.HORIZONTAL,
                    ((androidx.recyclerview.widget.LinearLayoutManager) pager.getLayoutManager())
                            .getOrientation());
        }

        finishCurrent();
    }

    private void verifyComicPageSurvivesRecreation(RecyclerView pager) throws Exception {
        // Scroll deep in comic mode and wait until the activity's own page
        // index settles (row heights land after bitmap decode), then capture
        // the exact index recreation must restore.
        instrumentation.runOnMainSync(() -> pager.scrollToPosition(2));
        instrumentation.waitForIdleSync();
        int expectedPage = pollCurrentIndex(2, 10_000);
        assertTrue("Comic scroll settles beyond page 0, got " + expectedPage, expectedPage >= 1);

        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                ImageViewerActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(() -> current.recreate());
            Activity restored = instrumentation.waitForMonitorWithTimeout(monitor, 20_000);
            assertNotNull("Viewer recreated", restored);
            current = (ImageViewerActivity) restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();

        View button = pollButton(15_000);
        assertNotNull("Button present after recreation", button);
        assertEquals("Comic mode restored from preference",
                context.getString(R.string.reading_mode_comic),
                button.getContentDescription().toString());
        assertTrue("Comic state selected after recreation", button.isSelected());
        RecyclerView recreatedPager = current.findViewById(R.id.pager);
        assertEquals("Vertical layout restored",
                RecyclerView.VERTICAL,
                ((androidx.recyclerview.widget.LinearLayoutManager) recreatedPager.getLayoutManager())
                        .getOrientation());
        int restoredPage = pollCurrentIndex(expectedPage, 10_000);
        assertEquals("Comic page restored after recreation", expectedPage, restoredPage);
        // Row heights land as bitmaps decode, so the restored scroll may anchor
        // one row early; the restored spread must still contain the page.
        long deadline = SystemClock.uptimeMillis() + 10_000;
        int firstVisible = -1;
        int lastVisible = -1;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Integer> first = new AtomicReference<>();
            AtomicReference<Integer> last = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                androidx.recyclerview.widget.LinearLayoutManager lm =
                        (androidx.recyclerview.widget.LinearLayoutManager)
                                recreatedPager.getLayoutManager();
                first.set(lm.findFirstVisibleItemPosition());
                last.set(lm.findLastVisibleItemPosition());
            });
            firstVisible = first.get() == null ? -1 : first.get();
            lastVisible = last.get() == null ? -1 : last.get();
            if (firstVisible == expectedPage || lastVisible == expectedPage) break;
            Thread.sleep(200);
        }
        assertTrue("Restored spread shows page " + expectedPage
                        + " (visible " + firstVisible + ".." + lastVisible + ")",
                firstVisible <= expectedPage && lastVisible >= expectedPage);

        // Leave the fixture in paged mode for the remaining themes.
        instrumentation.runOnMainSync(button::performClick);
        instrumentation.waitForIdleSync();
    }

    private int pollCurrentIndex(int expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int seen = -1;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Integer> value = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> value.set(readCurrentIndex()));
            seen = value.get() == null ? -1 : value.get();
            if (seen == expected) return seen;
            Thread.sleep(200);
        }
        return seen;
    }

    private int readCurrentIndex() {
        try {
            java.lang.reflect.Field field =
                    ImageViewerActivity.class.getDeclaredField("currentIndex");
            field.setAccessible(true);
            return field.getInt(current);
        } catch (Exception e) {
            throw new AssertionError("Cannot read currentIndex", e);
        }
    }

    private ImageViewerActivity launch() {
        ImageViewerActivity launched = (ImageViewerActivity) instrumentation.startActivitySync(
                new Intent(context, ImageViewerActivity.class)
                        .putExtra("image_path", firstImage)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        return launched;
    }

    private void finishCurrent() throws InterruptedException {
        ImageViewerActivity finishing = current;
        instrumentation.runOnMainSync(finishing::finish);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (!finishing.isDestroyed() && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        instrumentation.waitForIdleSync();
        current = null;
    }

    private View pollButton(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                if (current != null) found.set(current.findViewById(R.id.btnReadingMode));
            });
            if (found.get() != null && found.get().getWidth() > 0) return found.get();
            Thread.sleep(200);
        }
        return current == null ? null : current.findViewById(R.id.btnReadingMode);
    }

    private void capture(String theme, View button) throws Exception {
        // Let the header fade-in settle so the capture shows the steady state.
        Thread.sleep(800);
        instrumentation.waitForIdleSync();
        Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try {
            int[] loc = new int[2];
            button.getLocationOnScreen(loc);
            assertTrue("Button inside screenshot in " + theme,
                    loc[0] >= 0 && loc[0] + button.getWidth() <= screenshot.getWidth()
                            && loc[1] >= 0 && loc[1] + button.getHeight() <= screenshot.getHeight());
            File directory = new File(context.getExternalFilesDir(null), "comic_mode");
            assertTrue(directory.isDirectory() || directory.mkdirs());
            try (FileOutputStream out = new FileOutputStream(
                    new File(directory, "comic-" + theme + ".png"))) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
        } finally {
            screenshot.recycle();
        }
    }

    private static void deleteDir(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) child.delete();
        }
        dir.delete();
    }
}
