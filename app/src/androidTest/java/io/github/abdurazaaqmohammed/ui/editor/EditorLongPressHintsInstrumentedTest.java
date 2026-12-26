package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * EditorLongPressHints dialog (Wave E): builder-context construction with
 * app-font body/chrome. Contracts under test: unchecked OK does not
 * persist; checked OK persists; checked + host destroy persists through
 * the lifecycle dismiss (exactly-once guard shared with the OK path).
 * One hint can show per activity decor, so each leg uses a fresh host.
 */
@SdkSuppress(minSdkVersion = 29)
public class EditorLongPressHintsInstrumentedTest {

    private static final String KEY = "slice5_hints_test";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private Map<String, ?> hintPrefsBefore;
    private File fontFile;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        hintPrefsBefore = new HashMap<>(context
                .getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE)
                .getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "hints-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> {
            assertTrue(prefs.edit()
                    .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
            assertTrue(context.getSharedPreferences(
                    EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().remove(EditorLongPressHints.prefKey(KEY)).commit());
        });
        AppFont.invalidate();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                restore(context.getSharedPreferences(
                        EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE), hintPrefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void hintDialogChromeAndUncheckedOkDoesNotPersist() throws Exception {
        View dialog = showHint();
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "hint title");
            assertNotNull("Subtitle present", findTextContaining(dialog,
                    context.getString(R.string.long_press_hints_subtitle,
                            context.getString(R.string.html_viewer))));
            TextView target = findTextContaining(dialog,
                    context.getString(R.string.lp_target_more_menu));
            assertNotNull("Target row present", target);
            assertAppFont(target, "hint target (bold preserved)");
            assertEquals("Target stays bold under the app font",
                    Typeface.BOLD, target.getTypeface().getStyle());
            assertNotNull("Action row present", findTextContaining(dialog,
                    context.getString(R.string.lp_action_minimize)));
            assertNotNull("Don't-show-again checkbox present", findTextContaining(dialog,
                    context.getString(R.string.install_dont_show_again)));
            TextView ok = dialog.findViewById(android.R.id.button1);
            assertAppFont(ok, "hint OK");
        });
        assertButton48(dialog, android.R.id.button1);
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        assertFalse("Unchecked OK writes no dismissal pref", hintPref());
    }

    @Test public void checkedOkPersists() throws Exception {
        View dialog = showHint();
        com.google.android.material.checkbox.MaterialCheckBox box = checkBox(dialog);
        instrumentation.runOnMainSync(box::performClick);
        instrumentation.runOnMainSync(() ->
                assertTrue("Checkbox checked before OK", box.isChecked()));
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        assertTrue("Checked OK persists the dismissal pref", hintPref());
    }

    @Test public void checkedHostDestroyPersistsThroughDismiss() throws Exception {
        View dialog = showHint();
        com.google.android.material.checkbox.MaterialCheckBox box = checkBox(dialog);
        instrumentation.runOnMainSync(box::performClick);
        instrumentation.runOnMainSync(() -> host.finish());
        pollUntil(this::hintPref, "Destroy-dismiss persists the checked pref");
    }

    private View showHint() throws Exception {
        instrumentation.runOnMainSync(() -> EditorLongPressHints.showIfNeeded(
                host, KEY, R.string.html_viewer, EditorLongPressHints.minimizeHint()));
        View dialog = pollByTitle(context.getString(R.string.long_press_hints_title), 30_000);
        assertNotNull("Hint dialog shown", dialog);
        return dialog;
    }

    private boolean hintPref() {
        return context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(EditorLongPressHints.prefKey(KEY), false);
    }

    private com.google.android.material.checkbox.MaterialCheckBox checkBox(View dialog) {
        com.google.android.material.checkbox.MaterialCheckBox[] found = {null};
        instrumentation.runOnMainSync(() -> {
            for (com.google.android.material.checkbox.MaterialCheckBox candidate :
                    all(dialog, com.google.android.material.checkbox.MaterialCheckBox.class)) {
                found[0] = candidate;
            }
        });
        assertNotNull("MaterialCheckBox present", found[0]);
        return found[0];
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(200);
        }
        assertTrue(what, condition.getAsBoolean());
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Dialog dismissed");
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertButton48(View dialog, int id) throws Exception {
        pollUntil(() -> {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> {
                View button = dialog.findViewById(id);
                ok[0] = button != null && button.getHeight() >= dp(48)
                        && isAppFont((TextView) button);
            });
            return ok[0];
        }, "Button keeps 48dp + app font: " + id);
    }

    private boolean isAppFont(TextView view) {
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        if (font == null || view == null) return false;
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        return android.graphics.Typeface.create(font, style).equals(actual);
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private TextView findTextContaining(View root, String needle) {
        for (TextView text : all(root, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) {
                return text;
            }
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity act ? act : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
            return out.toString().trim();
        }
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
