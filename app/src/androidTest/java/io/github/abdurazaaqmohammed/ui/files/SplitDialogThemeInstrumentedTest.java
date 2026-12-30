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
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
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
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.util.text.FileSize;

/** Real split form and callbacks on a controlled host; no split/merge file operations. */
@SdkSuppress(minSdkVersion = 30)
public class SplitDialogThemeInstrumentedTest {
    private static final long MIB = 1024L * 1024;
    private static final long FILE_LENGTH = 120 * MIB + 17;
    private static final String FILE_NAME = "sample.zip";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final List<Request> requests = new ArrayList<>();
    private Context context;
    private ComponentGalleryActivity activity;
    private AlertDialog dialog;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;

    private record Request(long partBytes, String namingStyle, boolean deleteOriginal) {}

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        defaultsBefore = new HashMap<>(defaults().getAll());
        packsBefore = new HashMap<>(packPrefs().getAll());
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

    @Test public void renderedDefaultCustomAndCountStatesAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            show(FILE_LENGTH);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Three select-only controls", 3, all(dialogRoot(), MaterialAutoCompleteTextView.class).size());
                assertEquals("No platform spinners in the split form", 0, all(dialogRoot(), Spinner.class).size());
                assertEquals("Both numeric fields use outlined editors", 2, all(dialogRoot(), TextInputEditText.class).size());
                for (TextInputLayout field : all(dialogRoot(), TextInputLayout.class)) {
                    assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
                }
                assertTrue(radio(R.string.split_by_size).isChecked());
                assertEquals("25 MB (Email)", select(9).getText().toString());
                assertEquals("MB", select(3).getText().toString());
                assertFalse(deleteOriginal().isChecked());
                assertFalse(numeric(R.string.size).isShown());
                assertFalse(numeric(R.string.split_by_count).isShown());
                assertPreview(FILE_LENGTH, 25 * MIB, false);
            });
            captureAndCheck(theme, "default");

            choose(select(9), 8);
            setNumeric(R.string.size, "1.5");
            instrumentation.runOnMainSync(() -> {
                assertTrue(numeric(R.string.size).isShown());
                assertTrue(select(3).isShown());
                assertPreview(FILE_LENGTH, 3 * MIB / 2, false);
            });
            captureAndCheck(theme, "custom");

            chooseMode(R.string.split_by_count);
            setNumeric(R.string.split_by_count, "3");
            instrumentation.runOnMainSync(() -> {
                assertFalse(select(9).isShown());
                assertFalse(numeric(R.string.size).isShown());
                assertTrue(numeric(R.string.split_by_count).isShown());
                assertPreview(FILE_LENGTH, 41943046L, false);
            });
            captureAndCheck(theme, "count");
            cancel(false);
            closeHost();
        }
    }

    @Test public void displayedPresetsAndCustomUnitsSubmitExactRequests() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        long[] presetBytes = {10 * MIB, 25 * MIB, 50 * MIB, 100 * MIB,
                250 * MIB, 500 * MIB, 1024 * MIB, 2048 * MIB};
        for (int i = 0; i < presetBytes.length; i++) {
            show(FILE_LENGTH);
            choose(select(9), i);
            long expected = presetBytes[i];
            instrumentation.runOnMainSync(() -> {
                assertFalse(numeric(R.string.size).isShown());
                assertPreview(FILE_LENGTH, expected, false);
            });
            confirm(expected, "ext_numbered", false);
        }

        long[] customBytes = {1572864L, 1610612736L, 1536L};
        for (int unit = 0; unit < customBytes.length; unit++) {
            show(FILE_LENGTH);
            choose(select(9), 8);
            setNumeric(R.string.size, "1.5");
            choose(select(3), unit);
            choose(select(2), 1);
            toggleDeleteOriginal();
            long expected = customBytes[unit];
            instrumentation.runOnMainSync(() -> assertPreview(FILE_LENGTH, expected, true));
            confirm(expected, "part_ext", true);
        }
    }

    @Test public void numericFallbacksClampsAndModeDraftsKeepExistingSemantics() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        for (String invalid : new String[]{"", "."}) {
            show(FILE_LENGTH);
            choose(select(9), 8);
            setNumeric(R.string.size, invalid);
            confirm(100 * MIB, "ext_numbered", false);
        }
        for (String small : new String[]{"0", "0.0001"}) {
            show(FILE_LENGTH);
            choose(select(9), 8);
            setNumeric(R.string.size, small);
            confirm(1024L, "ext_numbered", false);
        }
        for (String invalid : new String[]{"", "0", "1", "999999999999999999999"}) {
            show(FILE_LENGTH);
            chooseMode(R.string.split_by_count);
            setNumeric(R.string.split_by_count, invalid);
            confirm(62914569L, "ext_numbered", false);
        }
        show(2049L);
        chooseMode(R.string.split_by_count);
        setNumeric(R.string.split_by_count, "100");
        confirm(1024L, "ext_numbered", false);

        show(FILE_LENGTH);
        choose(select(9), 8);
        setNumeric(R.string.size, "1.5");
        choose(select(3), 2);
        choose(select(2), 1);
        chooseMode(R.string.split_by_count);
        setNumeric(R.string.split_by_count, "3");
        chooseMode(R.string.split_by_size);
        instrumentation.runOnMainSync(() -> {
            assertEquals("1.5", numeric(R.string.size).getText().toString());
            assertEquals("KB", select(3).getText().toString());
            assertPreview(FILE_LENGTH, 1536L, true);
        });
        chooseMode(R.string.split_by_count);
        instrumentation.runOnMainSync(() -> {
            assertEquals("3", numeric(R.string.split_by_count).getText().toString());
            assertPreview(FILE_LENGTH, 41943046L, true);
        });
        toggleDeleteOriginal();
        confirm(41943046L, "part_ext", true);
    }

    @Test public void defaultThresholdsAndCancellationKeepTheirContracts() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        long[] lengths = {50 * MIB, 50 * MIB + 1, 200 * MIB, 200 * MIB + 1,
                500 * MIB, 500 * MIB + 1, 2000 * MIB, 2000 * MIB + 1};
        long[] expected = {10 * MIB, 25 * MIB, 25 * MIB, 50 * MIB,
                50 * MIB, 100 * MIB, 100 * MIB, 250 * MIB};
        for (int i = 0; i < lengths.length; i++) {
            show(lengths[i]);
            confirm(expected[i], "ext_numbered", false);
        }
        for (boolean back : new boolean[]{false, true}) {
            show(FILE_LENGTH);
            choose(select(9), 8);
            setNumeric(R.string.size, "12");
            choose(select(2), 1);
            toggleDeleteOriginal();
            cancel(back);
        }
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        settle();
    }

    private void show(long length) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Previous dialog is closed", dialog == null || !dialog.isShowing());
            requests.clear();
            dialog = SplitDialog.showSplit(activity, FILE_NAME, length,
                    (bytes, naming, delete) -> requests.add(new Request(bytes, naming, delete)));
        });
        settle();
        instrumentation.runOnMainSync(() -> assertTrue("Real split dialog is showing", dialog.isShowing()));
    }

    /** Operates on a laid-out row in the actual exposed-dropdown window. */
    private void choose(MaterialAutoCompleteTextView input, int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Choice is visible", input.isShown());
            input.requestFocus();
            input.requestRectangleOnScreen(new Rect(0, 0, input.getWidth(), input.getHeight()), true);
        });
        settle();
        instrumentation.runOnMainSync(() -> assertTrue("Open the displayed dropdown", input.performClick()));
        settle();
        AtomicReference<ListView> popup = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                for (ListView list : all(root, ListView.class)) {
                    if (list.isShown() && list.getAdapter() != null
                            && list.getAdapter().getCount() == input.getAdapter().getCount()) {
                        popup.set(list);
                        break;
                    }
                }
            }
            assertNotNull("Actual dropdown is displayed", popup.get());
            assertEquals("Reopening retains all options", input.getAdapter().getCount(),
                    popup.get().getAdapter().getCount());
            popup.get().setSelection(position);
        });
        settle();
        instrumentation.runOnMainSync(() -> {
            ListView list = popup.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertNotNull("Selected option is laid out", row);
            assertTrue("Selected option is shown", row.isShown());
            assertTrue(list.performItemClick(row, position, list.getAdapter().getItemId(position)));
            assertEquals(input.getAdapter().getItem(position).toString(), input.getText().toString());
        });
        settle();
    }

    private void chooseMode(int label) throws Exception {
        MaterialRadioButton button = radio(label);
        scrollIntoView(button);
        instrumentation.runOnMainSync(() -> {
            button.performClick();
            assertTrue("Requested split mode is checked", button.isChecked());
        });
        settle();
        instrumentation.runOnMainSync(() -> {
            boolean bySize = label == R.string.split_by_size;
            assertEquals("Size mode checked state", bySize, radio(R.string.split_by_size).isChecked());
            assertEquals("Count mode checked state", !bySize, radio(R.string.split_by_count).isChecked());
            assertEquals("Preset follows size mode", bySize, select(9).isShown());
            assertEquals("Count input follows count mode", !bySize, numeric(R.string.split_by_count).isShown());
        });
    }

    private void toggleDeleteOriginal() throws Exception {
        MaterialCheckBox checkbox = deleteOriginal();
        assertNotNull("Delete-original control is present", checkbox);
        scrollIntoView(checkbox);
        instrumentation.runOnMainSync(() -> {
            boolean previous = checkbox.isChecked();
            checkbox.performClick();
            assertEquals("Click toggles delete-original state", !previous, checkbox.isChecked());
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
        instrumentation.runOnMainSync(() -> {
            Rect visible = new Rect();
            assertTrue("Click target is on screen", target.getGlobalVisibleRect(visible));
            assertEquals("Click target fits horizontally", target.getWidth(), visible.width());
            assertEquals("Click target fits vertically", target.getHeight(), visible.height());
        });
    }

    private void setNumeric(int label, String value) throws Exception {
        instrumentation.runOnMainSync(() -> numeric(label).setText(value));
        settle();
    }

    private void confirm(long expectedBytes, String expectedNaming, boolean expectedDelete) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Selection and typing alone do not submit", requests.isEmpty());
            assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        });
        settle();
        instrumentation.runOnMainSync(() -> {
            assertFalse("Split confirmation dismisses", dialog.isShowing());
            assertEquals("One operation request", 1, requests.size());
            Request request = requests.get(0);
            assertEquals("Exact byte size submitted", expectedBytes, request.partBytes());
            assertEquals(expectedNaming, request.namingStyle());
            assertEquals(expectedDelete, request.deleteOriginal());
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

    private void assertPreview(long length, long bytes, boolean partStyle) {
        int parts = (int) Math.ceil((double) length / bytes);
        String first = partStyle ? "sample.part1.zip" : "sample.zip.001";
        String last = partStyle ? "sample.part" + parts + ".zip"
                : "sample.zip." + String.format(Locale.ROOT, "%03d", parts);
        String expected = context.getString(R.string.split_result_preview, parts,
                FileSize.getHumanReadableFileSize(bytes)) + "\n" + first + " → " + last;
        assertNotNull("Live preview reflects selected size and output names", text(dialogRoot(), expected));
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
            instrumentation.runOnMainSync(() -> {
                ScrollView scroll = first(dialogRoot(), ScrollView.class);
                Rect rect = bounds(scroll);
                int surface = screenshot.getPixel(rect.left + 1, rect.top + rect.height() / 2);
                double luminance = ColorUtils.calculateLuminance(surface);
                assertTrue("Dialog surface follows " + theme, BuiltInThemes.LIGHT_ID.equals(theme)
                        ? luminance > 0.5 : luminance < 0.2);
                for (TextInputLayout field : all(dialogRoot(), TextInputLayout.class)) {
                    if (!field.isShown()) continue;
                    EditText input = field.getEditText();
                    assertNotNull(input);
                    assertTrue("Field text contrasts in " + theme + "/" + state,
                            ColorUtils.calculateContrast(input.getCurrentTextColor(), surface) >= 4.5);
                    Rect visible = new Rect();
                    assertTrue("Field occupies the dialog", input.getGlobalVisibleRect(visible));
                    assertEquals("Field fits horizontally", input.getWidth(), visible.width());
                    assertTrue("Field has a usable width", input.getWidth() >= dp(48));
                }
                for (int which : new int[]{AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE}) {
                    TextView button = dialog.getButton(which);
                    assertTrue("Dialog actions retain 48dp targets", button.getHeight() >= dp(48));
                    assertNotNull(button.getLayout());
                    for (int line = 0; line < button.getLineCount(); line++) {
                        assertEquals("Action labels fit", 0, button.getLayout().getEllipsisCount(line));
                    }
                }
            });
            File directory = new File(context.getExternalFilesDir(null), "split_dialog");
            assertTrue(directory.isDirectory() || directory.mkdirs());
            try (FileOutputStream output = new FileOutputStream(new File(directory,
                    theme + "_" + state + ".png"))) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output));
            }
        } finally {
            screenshot.recycle();
        }
    }

    private MaterialAutoCompleteTextView select(int optionCount) {
        for (MaterialAutoCompleteTextView input : all(dialogRoot(), MaterialAutoCompleteTextView.class)) {
            if (input.getAdapter().getCount() == optionCount) return input;
        }
        throw new AssertionError("Missing selection with " + optionCount + " options");
    }

    private EditText numeric(int label) {
        String hint = context.getString(label);
        for (TextInputLayout field : all(dialogRoot(), TextInputLayout.class)) {
            if (field.getEditText() instanceof TextInputEditText && hint.contentEquals(field.getHint())) {
                return field.getEditText();
            }
        }
        throw new AssertionError("Missing numeric field " + hint);
    }

    private MaterialRadioButton radio(int label) {
        for (MaterialRadioButton button : all(dialogRoot(), MaterialRadioButton.class)) {
            if (context.getString(label).contentEquals(button.getText())) return button;
        }
        throw new AssertionError("Missing split mode");
    }

    private MaterialCheckBox deleteOriginal() { return first(dialogRoot(), MaterialCheckBox.class); }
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
