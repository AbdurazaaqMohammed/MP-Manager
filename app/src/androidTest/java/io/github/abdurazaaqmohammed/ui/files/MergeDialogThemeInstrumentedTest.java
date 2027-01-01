package io.github.abdurazaaqmohammed.ui.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.util.text.FileSize;

/** Real merge form and callbacks using explicit metadata; no merge/deletion operations. */
@SdkSuppress(minSdkVersion = 30)
public class MergeDialogThemeInstrumentedTest {
    private static final long MIB = 1024L * 1024;
    private static final long[] PART_LENGTHS = {10 * MIB, 20 * MIB, 5 * MIB + 17};
    private static final String OUTPUT_NAME = "sample.zip";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final List<Request> requests = new ArrayList<>();
    private Context context;
    private ComponentGalleryActivity activity;
    private AlertDialog dialog;
    private List<File> parts;
    private List<File> shownParts;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;

    private record Request(List<File> parts, File outputFile, boolean deleteParts) {}

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        defaultsBefore = new HashMap<>(defaults().getAll());
        packsBefore = new HashMap<>(packPrefs().getAll());
        // File identities only: the form receives lengths and a suggested name explicitly.
        File directory = new File(context.getCacheDir(), "merge_dialog_metadata");
        parts = List.of(new File(directory, "sample.zip.001"),
                new File(directory, "sample.zip.002"), new File(directory, "sample.zip.010"));
        instrumentation.runOnMainSync(() -> {
            ComponentGalleryActivity.setReviewConfiguration(null);
            ThemePacks.deactivate(context);
            assertTrue(defaults().edit().remove(ThemeRegistry.ACCENT_PREF_KEY)
                    .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY).commit());
        });
    }

    @After public void tearDown() throws Exception {
        closeHost();
        if (defaultsBefore != null) {
            restore(defaults(), defaultsBefore);
            restore(packPrefs(), packsBefore);
            ThemePacks.invalidateCachedSnapshot();
            instrumentation.runOnMainSync(() -> {
                ComponentGalleryActivity.setReviewConfiguration(null);
                ThemeRegistry.reload(context);
            });
        }
    }

    @Test public void renderedDefaultsAndSelectionsAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            show();
            instrumentation.runOnMainSync(() -> {
                assertEquals("One outlined filename editor", 1,
                        all(dialogRoot(), TextInputEditText.class).size());
                assertEquals("No extra raw editors", 1, all(dialogRoot(), EditText.class).size());
                assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, outputField().getBoxBackgroundMode());
                assertEquals(OUTPUT_NAME, outputName().getText().toString());
                assertEquals("One checkbox per part plus deletion", parts.size() + 1,
                        all(dialogRoot(), MaterialCheckBox.class).size());
                for (CheckBox box : all(dialogRoot(), CheckBox.class)) {
                    assertTrue("All check controls are Material", box instanceof MaterialCheckBox);
                }
                for (int i = 0; i < parts.size(); i++) {
                    assertEquals("Part labels retain metadata order", partLabel(i), part(i).getText().toString());
                    assertTrue("All parts start selected", part(i).isChecked());
                }
                assertFalse("Deletion is opt-in", deleteParts().isChecked());
                String info = context.getString(R.string.merge_split_files) + ": 3 ("
                        + FileSize.getHumanReadableFileSize(35 * MIB + 17) + ")";
                assertNotNull("Summary retains part count and total length", text(dialogRoot(), info));
            });
            captureAndCheck(theme, "default");

            togglePart(1);
            setOutputName("  combined output.zip  ");
            toggle(deleteParts());
            captureAndCheck(theme, "selected");
            confirm(List.of(parts.get(0), parts.get(2)), "combined output.zip", true);
            closeHost();
        }
    }

    @Test public void selectionsKeepMetadataOrderAndAllowOnePart() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        show();
        togglePart(0);
        togglePart(2);
        togglePart(2);
        togglePart(0);
        togglePart(1);
        confirm(List.of(parts.get(0), parts.get(2)), OUTPUT_NAME, false);

        File otherDirectory = new File(context.getCacheDir(), "merge_dialog_other_metadata");
        List<File> differentParents = List.of(parts.get(0),
                new File(otherDirectory, "sample.zip.002"),
                new File(otherDirectory, "sample.zip.010"));
        show(differentParents);
        togglePart(0);
        togglePart(2);
        // Even with the first part unchecked, output stays beside the original first part.
        confirm(List.of(differentParents.get(1)), OUTPUT_NAME, false);
    }

    @Test public void filenameFallbackAndEmptySelectionKeepExistingContracts() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        for (String blank : new String[]{"", "   "}) {
            show();
            setOutputName(blank);
            confirm(parts, OUTPUT_NAME, false);
        }

        show();
        for (int i = 0; i < parts.size(); i++) togglePart(i);
        setOutputName("ignored.zip");
        toggle(deleteParts());
        instrumentation.getUiAutomation().executeAndWaitForEvent(() ->
                instrumentation.runOnMainSync(() -> {
                    assertTrue("Editing alone never submits", requests.isEmpty());
                    assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
                }), event -> event.getEventType() == android.view.accessibility.AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED
                        && event.getText().toString().contains(context.getString(R.string.split_no_parts_selected)), 5_000);
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            assertFalse("Empty selection still dismisses the dialog", dialog.isShowing());
            assertTrue("Empty selection never starts an operation", requests.isEmpty());

        });
    }

    @Test public void cancelAndBackDiscardChangedDrafts() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        for (boolean back : new boolean[]{false, true}) {
            show();
            togglePart(0);
            setOutputName("cancelled.zip");
            toggle(deleteParts());
            cancel(back);
            show();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Reopening restores the suggested name", OUTPUT_NAME,
                        outputName().getText().toString());
                for (int i = 0; i < parts.size(); i++) {
                    assertTrue("Reopening selects all parts", part(i).isChecked());
                }
                assertFalse("Reopening clears deletion", deleteParts().isChecked());
            });
            cancel(false);
        }
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        settle();
    }

    private void show() throws Exception { show(parts); }

    private void show(List<File> orderedParts) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Previous dialog is closed", dialog == null || !dialog.isShowing());
            requests.clear();
            shownParts = new ArrayList<>(orderedParts);
            dialog = SplitDialog.showMerge(activity, shownParts, PART_LENGTHS.clone(), OUTPUT_NAME,
                    (selected, output, delete) -> requests.add(new Request(
                            new ArrayList<>(selected), output, delete)));
        });
        settle();
        instrumentation.runOnMainSync(() -> assertTrue("Real merge dialog is showing", dialog.isShowing()));
    }

    private void togglePart(int index) throws Exception { toggle(part(index)); }

    private void toggle(MaterialCheckBox checkbox) throws Exception {
        scrollIntoView(checkbox);
        instrumentation.runOnMainSync(() -> {
            boolean previous = checkbox.isChecked();
            checkbox.performClick();
            assertEquals("Click toggles the requested control", !previous, checkbox.isChecked());
            assertTrue("Selection changes never submit", requests.isEmpty());
        });
        settle();
    }

    private void scrollIntoView(View target) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Click target is shown", target.isShown());
            assertTrue("Click target is enabled", target.isEnabled());
            target.requestRectangleOnScreen(new Rect(0, 0, target.getWidth(), target.getHeight()), true);
        });
        settle();
        instrumentation.runOnMainSync(() -> assertFullyVisible(target));
    }

    private void setOutputName(String name) throws Exception {
        instrumentation.runOnMainSync(() -> outputName().setText(name));
        settle();
    }

    private void confirm(List<File> expectedParts, String expectedName, boolean expectedDelete) throws Exception {
        File expectedOutput = new File(shownParts.get(0).getParentFile(), expectedName);
        instrumentation.runOnMainSync(() -> {
            assertTrue("Selection and typing alone never submit", requests.isEmpty());
            assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        });
        settle();
        instrumentation.runOnMainSync(() -> {
            assertFalse("Merge confirmation dismisses", dialog.isShowing());
            assertEquals("One operation request", 1, requests.size());
            Request request = requests.get(0);
            assertEquals("Selected files retain their original order", expectedParts, request.parts());
            assertEquals("Output name and directory are preserved", expectedOutput, request.outputFile());
            assertEquals(expectedDelete, request.deleteParts());
        });
    }

    private void cancel(boolean back) throws Exception {
        if (back) instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        else instrumentation.runOnMainSync(() ->
                assertTrue(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()));
        settle();
        instrumentation.runOnMainSync(() -> {
            assertFalse("Cancel/Back dismisses", dialog.isShowing());
            assertTrue("Cancel/Back never submits an operation", requests.isEmpty());
        });
    }

    private void captureAndCheck(String theme, String state) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ScrollView scroll = first(dialogRoot(), ScrollView.class);
            assertNotNull(scroll);
            scroll.fullScroll(View.FOCUS_UP);
        });
        settle();
        float windowScale = android.provider.Settings.Global.getFloat(context.getContentResolver(),
                android.provider.Settings.Global.WINDOW_ANIMATION_SCALE, 1f);
        float transitionScale = android.provider.Settings.Global.getFloat(context.getContentResolver(),
                android.provider.Settings.Global.TRANSITION_ANIMATION_SCALE, 1f);
        android.os.SystemClock.sleep(Math.min(2000,
                Math.max(0, Math.round(400 * Math.max(windowScale, transitionScale)))));
        Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try {
            File directory = new File(context.getExternalFilesDir(null), "merge_dialog");
            assertTrue(directory.isDirectory() || directory.mkdirs());
            try (FileOutputStream output = new FileOutputStream(new File(directory,
                    theme + "_" + state + ".png"))) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output));
            }
            instrumentation.runOnMainSync(() -> {
                Rect rect = bounds(first(dialogRoot(), ScrollView.class));
                int surface = screenshot.getPixel(rect.left + 1, rect.top + rect.height() / 2);
                double luminance = ColorUtils.calculateLuminance(surface);
                assertTrue("Dialog surface follows " + theme, BuiltInThemes.LIGHT_ID.equals(theme)
                        ? luminance > 0.5 : luminance < 0.2);
                ImageView icon = dialog.findViewById(android.R.id.icon);
                assertNotNull("Merge title icon is present", icon);
                assertFullyVisible(icon);
                Rect iconRect = bounds(icon);
                int contrastingPixels = 0;
                for (int y = iconRect.top; y < iconRect.bottom; y++) {
                    for (int x = iconRect.left; x < iconRect.right; x++) {
                        if (ColorUtils.calculateContrast(screenshot.getPixel(x, y), surface) >= 3.0) {
                            contrastingPixels++;
                        }
                    }
                }
                assertTrue("Rendered title icon contrasts in " + theme + "/" + state,
                        contrastingPixels >= Math.max(1, iconRect.width() * iconRect.height() / 20));
                EditText input = outputName();
                assertTrue("Filename text contrasts in " + theme + "/" + state,
                        ColorUtils.calculateContrast(input.getCurrentTextColor(), surface) >= 4.5);
                // TextInputEditText can report its enclosing field's visible rectangle.
                // Check that complete field, including its label, against its own dimensions.
                assertFullyVisible(outputField());
                assertTrue("Filename field has a usable width", input.getWidth() >= dp(48));
                for (MaterialCheckBox box : all(dialogRoot(), MaterialCheckBox.class)) {
                    assertTrue("Checkbox labels contrast in " + theme + "/" + state,
                            ColorUtils.calculateContrast(box.getCurrentTextColor(), surface) >= 4.5);
                    assertTrue("Checkboxes retain 48dp targets", box.getHeight() >= dp(48));
                    assertFullyVisible(box);
                    assertNoEllipsis(box);
                }
                for (int which : new int[]{AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE}) {
                    TextView button = dialog.getButton(which);
                    assertTrue("Actions retain 48dp targets", button.getHeight() >= dp(48));
                    assertFullyVisible(button);
                    assertNoEllipsis(button);
                }
            });
        } finally {
            screenshot.recycle();
        }
    }

    private TextInputLayout outputField() {
        for (TextInputLayout field : all(dialogRoot(), TextInputLayout.class)) {
            if (context.getString(R.string.output_filename).contentEquals(field.getHint())) return field;
        }
        throw new AssertionError("Missing output filename field");
    }

    private EditText outputName() { return outputField().getEditText(); }

    private MaterialCheckBox part(int index) {
        List<MaterialCheckBox> boxes = all(dialogRoot(), MaterialCheckBox.class);
        boxes.remove(deleteParts());
        return boxes.get(index);
    }

    private MaterialCheckBox deleteParts() {
        for (MaterialCheckBox box : all(dialogRoot(), MaterialCheckBox.class)) {
            if (context.getString(R.string.delete_parts_after_merge).contentEquals(box.getText())) return box;
        }
        throw new AssertionError("Missing delete-parts control");
    }

    private String partLabel(int index) {
        return shownParts.get(index).getName() + " ("
                + FileSize.getHumanReadableFileSize(PART_LENGTHS[index]) + ")";
    }

    private View dialogRoot() { return dialog.getWindow().getDecorView(); }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private SharedPreferences defaults() { return PreferenceManager.getDefaultSharedPreferences(context); }
    private SharedPreferences packPrefs() { return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE); }

    private void settle() throws Exception {
        instrumentation.waitForIdleSync();
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> {
            View root = dialog != null && dialog.isShowing() ? dialogRoot() : activity.getWindow().getDecorView();
            root.postOnAnimation(() -> root.postOnAnimation(frames::countDown));
        });
        assertTrue("Dialog frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.getUiAutomation().waitForIdle(300, 5000);
    }

    private void closeHost() throws Exception {
        if (activity == null) return;
        Activity closing = activity;
        CountDownLatch destroyed = new CountDownLatch(1);
        ActivityLifecycleCallback callback = (changed, stage) -> {
            if (changed == closing && stage == Stage.DESTROYED) destroyed.countDown();
        };
        instrumentation.runOnMainSync(() -> {
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
            if (dialog != null && dialog.isShowing()) dialog.dismiss();
            if (closing.isDestroyed()) destroyed.countDown();
            else if (!closing.isFinishing()) closing.finish();
        });
        try {
            assertTrue("Host is destroyed before restoring preferences", destroyed.await(10, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
            activity = null;
            dialog = null;
        } finally {
            instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance()
                    .removeLifecycleCallback(callback));
        }
    }

    private static void assertFullyVisible(View view) {
        Rect visible = new Rect();
        assertTrue("Control is on screen", view.getGlobalVisibleRect(visible));
        assertEquals("Control fits horizontally", view.getWidth(), visible.width());
        assertEquals("Control fits vertically", view.getHeight(), visible.height());
    }

    private static void assertNoEllipsis(TextView view) {
        assertNotNull("Text is laid out", view.getLayout());
        for (int line = 0; line < view.getLineCount(); line++) {
            assertEquals("Control labels fit", 0, view.getLayout().getEllipsisCount(line));
        }
    }

    private static Rect bounds(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    private static TextView text(View view, String value) {
        for (TextView candidate : all(view, TextView.class)) {
            if (value.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }

    private static <T extends View> T first(View view, Class<T> type) {
        List<T> matches = all(view, type);
        return matches.isEmpty() ? null : matches.get(0);
    }

    private static <T extends View> List<T> all(View view, Class<T> type) {
        List<T> matches = new ArrayList<>();
        if (type.isInstance(view)) matches.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) matches.addAll(all(group.getChildAt(i), type));
        }
        return matches;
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
