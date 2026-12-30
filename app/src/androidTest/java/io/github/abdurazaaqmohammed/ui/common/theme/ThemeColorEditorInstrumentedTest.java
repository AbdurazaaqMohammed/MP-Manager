package io.github.abdurazaaqmohammed.ui.common.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.LocalThemes;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.views.ColorWheelView;

/** Real color subdialogs on the gallery host, using unsaved in-memory theme drafts. */
@SdkSuppress(minSdkVersion = 29)
public class ThemeColorEditorInstrumentedTest {
    private static final String PRIMARY = "colorPrimary";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private String savedTheme;
    private ComponentGalleryActivity activity;
    private View editorRoot;
    private View colorRoot;
    private View primaryChip;
    private LocalThemes.Draft draft;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Color editor tests require the isolated editorRegressionBuild",
                context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
    }

    @After public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            cancelIfAttached(colorRoot);
            cancelIfAttached(editorRoot);
            if (activity != null) activity.finish();
            ComponentGalleryActivity.setReviewConfiguration(null);
            if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
        });
        instrumentation.waitForIdleSync();
    }

    @Test public void themedHexEditsStageOpaqueAndTransparentColorsUntilOk() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            open(theme);
            Map<String, Integer> expected = new LinkedHashMap<>(draft.colors);

            View opaque = openColor();
            assertField(opaque, "#FF336699");
            capture(opaque, theme + "_opaque.png");
            setHex(opaque, "  #11aaee  ");
            assertEquals("Hex edits stay local until OK", expected, draft.colors);
            clickAction(opaque, android.R.id.button1);
            expected.put(PRIMARY, 0xFF11AAEE);
            assertEquals("Six digits keep the initial opaque alpha; other tokens survive",
                    expected, draft.colors);

            View transparent = openColor();
            setHex(transparent, "#00FFFFFF");
            assertEquals("Transparent edits are staged too", expected, draft.colors);
            assertField(transparent, "#00FFFFFF");
            capture(transparent, theme + "_transparent.png");
            clickAction(transparent, android.R.id.button1);
            expected.put(PRIMARY, 0x00FFFFFF);
            assertEquals("Eight digits preserve fully transparent alpha", expected, draft.colors);
            assertNull("Subdialog OK does not save a local theme", draft.key);
            assertEquals("Subdialog OK does not apply a theme", theme,
                    ThemeRegistry.getCurrentId(context));
            closeHost();
        }
    }

    @Test public void malformedHexCancelBackAndResetPreserveDraftContracts() throws Exception {
        open(BuiltInThemes.LIGHT_ID);
        Map<String, Integer> expected = new LinkedHashMap<>(draft.colors);

        View malformed = openColor();
        setHex(malformed, "#AABBCC");
        setHex(malformed, "not a color");
        assertEquals("Malformed input must not alter the draft while editing", expected, draft.colors);
        clickAction(malformed, android.R.id.button1);
        expected.put(PRIMARY, 0xFFAABBCC);
        assertEquals("OK after malformed input retains the last valid chosen color",
                expected, draft.colors);

        View cancelled = openColor();
        setHex(cancelled, "#80442211");
        clickAction(cancelled, android.R.id.button2);
        assertEquals("Cancel discards a valid pending color", expected, draft.colors);

        View backedOut = openColor();
        assertField(backedOut, "#FFAABBCC");
        setHex(backedOut, "#00442211");
        hideIme(backedOut);
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        awaitDetached(backedOut);
        colorRoot = null;
        assertEquals("Back discards the pending color", expected, draft.colors);

        View alpha = openColor();
        setHex(alpha, "#80442211");
        setHex(alpha, "ABCDEF");
        clickAction(alpha, android.R.id.button1);
        expected.put(PRIMARY, 0x80ABCDEF);
        assertEquals("Six-digit edits retain an existing non-opaque alpha", expected, draft.colors);

        View reset = openColor();
        setHex(reset, "#00FFFFFF");
        clickAction(reset, android.R.id.button3);
        expected.remove(PRIMARY);
        assertEquals("Reset removes only this token, including its pending edit", expected, draft.colors);
        instrumentation.runOnMainSync(() -> assertNotNull("Editor chip shows the fallback state",
                findText(primaryChip, activity.getString(R.string.theme_editor_default))));

        View unset = openColor();
        assertField(unset, "#FF6750A4");
        instrumentation.runOnMainSync(() -> assertEquals("Unset tokens have no Reset action",
                View.GONE, unset.findViewById(android.R.id.button3).getVisibility()));
        clickAction(unset, android.R.id.button2);
        assertEquals("Cancelling the fallback does not reinsert a removed token", expected, draft.colors);
    }

    private void open(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ThemeRegistry.setCurrentId(context, theme);
            Configuration configuration = new Configuration();
            configuration.fontScale = 1.3f;
            configuration.setLocale(new Locale("ar"));
            configuration.setLayoutDirection(new Locale("ar"));
            ComponentGalleryActivity.setReviewConfiguration(configuration);
        });
        activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
        draft = LocalThemes.newDraft("Color review draft", false);
        draft.colors.put(PRIMARY, 0xFF336699);
        Method show = ThemeEditorDialog.class.getDeclaredMethod("showEditor", AppCompatActivity.class,
                ExternalSettingLauncher.class, LauncherIconChoices.class, Runnable.class, LocalThemes.Draft.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(null, activity, null, null, null, draft);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        editorRoot = awaitWindow(false);
        instrumentation.runOnMainSync(() -> {
            TextView caption = findText(editorRoot, "Primary");
            assertNotNull("Editor exposes the Primary chip", caption);
            primaryChip = (View) caption.getParent();
        });
    }

    private View openColor() throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(primaryChip.performClick()));
        colorRoot = awaitWindow(true);
        settle(colorRoot);
        return colorRoot;
    }

    private View awaitWindow(boolean color) {
        View[] found = new View[1];
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (found[0] == null && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (!root.isShown() || root.findViewById(android.R.id.button1) == null) continue;
                    if (color ? find(root, ColorWheelView.class) != null
                            : findText(root, activity.getString(R.string.theme_editor_save)) != null) {
                        found[0] = root;
                    }
                }
            });
            if (found[0] == null) SystemClock.sleep(20);
        }
        assertNotNull("Expected theme editor window", found[0]);
        return found[0];
    }

    private void assertField(View root, String expectedText) {
        instrumentation.runOnMainSync(() -> {
            TextInputLayout field = find(root, TextInputLayout.class);
            assertNotNull("Color editor exposes an outlined hex field", field);
            assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
            assertEquals(View.LAYOUT_DIRECTION_RTL, field.getLayoutDirection());
            assertEquals(1.3f, field.getResources().getConfiguration().fontScale, 0.01f);
            assertEquals("#AARRGGBB", String.valueOf(field.getHint()));
            EditText input = field.getEditText();
            assertNotNull(input);
            assertEquals(expectedText, String.valueOf(input.getText()));
            assertEquals(1, input.getMaxLines());
            assertEquals(MaterialColors.getColor(input.getContext(),
                    com.google.android.material.R.attr.colorOnSurface, 0), input.getCurrentTextColor());
            AccessibilityNodeInfo node = input.createAccessibilityNodeInfo();
            try {
                assertEquals("Hex format remains an accessible label", "#AARRGGBB",
                        String.valueOf(node.getHintText()));
            } finally {
                node.recycle();
            }
            assertTrue("Full ARGB value fits at the review font size",
                    input.getPaint().measureText(expectedText)
                            <= input.getWidth() - input.getCompoundPaddingLeft() - input.getCompoundPaddingRight());
            int minimum = (int) (48 * root.getResources().getDisplayMetrics().density);
            for (int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                TextView action = root.findViewById(id);
                if (action.getVisibility() != View.VISIBLE) continue;
                assertTrue("Dialog action keeps a 48dp target",
                        action.getWidth() >= minimum && action.getHeight() >= minimum);
                assertNotNull(action.getLayout());
                for (int line = 0; line < action.getLineCount(); line++) {
                    assertEquals("Dialog action text fits", 0, action.getLayout().getEllipsisCount(line));
                }
            }
        });
    }

    private void setHex(View root, String text) throws Exception {
        instrumentation.runOnMainSync(() -> find(root, TextInputLayout.class).getEditText().setText(text));
        settle(root);
    }

    private void clickAction(View root, int id) {
        instrumentation.runOnMainSync(() -> assertTrue(root.findViewById(id).performClick()));
        awaitDetached(root);
        colorRoot = null;
    }

    private void hideIme(View root) {
        instrumentation.runOnMainSync(() -> ((InputMethodManager) activity.getSystemService(
                Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(), 0));
        boolean[] hidden = {false};
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (!hidden[0] && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(root);
                hidden[0] = insets == null || !insets.isVisible(WindowInsetsCompat.Type.ime());
            });
            if (!hidden[0]) SystemClock.sleep(20);
        }
        assertTrue("Keyboard is hidden before dialog Back cancellation", hidden[0]);
        instrumentation.waitForIdleSync();
    }

    private void awaitDetached(View root) {
        boolean[] attached = {true};
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (attached[0] && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (attached[0]) SystemClock.sleep(20);
        }
        assertFalse("Resolved subdialog window closes", attached[0]);
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        instrumentation.runOnMainSync(() -> {
            cancelIfAttached(editorRoot);
            activity.finish();
        });
        instrumentation.waitForIdleSync();
        activity = null;
        editorRoot = null;
        primaryChip = null;
    }

    private static void cancelIfAttached(View root) {
        if (root != null && root.isAttachedToWindow()) root.findViewById(android.R.id.button2).performClick();
    }

    private void settle(View root) throws Exception {
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> root.postOnAnimation(() ->
                root.postOnAnimation(frames::countDown)));
        assertTrue("Dialog frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

    private void capture(View root, String name) throws Exception {
        settle(root);
        instrumentation.getUiAutomation().waitForIdle(250, 3000);
        Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try {
            File folder = new File(context.getExternalFilesDir(null), "theme_color_editor_review");
            assertTrue(folder.isDirectory() || folder.mkdirs());
            try (FileOutputStream output = new FileOutputStream(new File(folder, name))) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output));
            }
        } finally {
            screenshot.recycle();
        }
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView label && text.contentEquals(label.getText())) return label;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }
}
