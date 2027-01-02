package io.github.abdu.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import io.github.abdu.ui.files.LauncherIconDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.main.LauncherIcons;

/**
 * LauncherIconDialog (Wave B settings): builder-context bounded-scroll
 * chooser with app-font note/labels, 48dp rows, and the immediate-apply
 * selection contract through LauncherIcons.
 */
@SdkSuppress(minSdkVersion = 29)
public class LauncherIconDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;
    private String initialSelection;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fontFile = new File(context.getFilesDir(), "launcher-icon-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> initialSelection = LauncherIcons.selection(host));
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                if (initialSelection != null) {
                    LauncherIcons.setSelection(host, initialSelection);
                }
                host.finish();
            });
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void chooserChromeBoundedScrollAndPickApplies() throws Exception {
        LauncherIcons.Choice[] choices = LauncherIcons.choices();
        assertTrue("Bundled choices present", choices.length > 1);
        String targetId = null;
        int targetLabelRes = 0;
        for (LauncherIcons.Choice choice : choices) {
            if (!choice.id.equals(initialSelection)) {
                targetId = choice.id;
                targetLabelRes = choice.labelRes;
                break;
            }
        }
        assertNotNull("A non-selected choice exists", targetId);
        final String expectedId = targetId;
        final int expectedLabelRes = targetLabelRes;

        instrumentation.runOnMainSync(() -> LauncherIconDialog.show(host));
        View dialog = pollByTitle(host.getString(R.string.app_icon_title), 30_000);
        assertNotNull("App icon chooser shown", dialog);
        pollUntil(() -> !all(dialog, RadioButton.class).isEmpty()
                && radioForLabel(dialog, expectedLabelRes) != null, "Chooser rows laid out");

        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "icon title");
            List<NestedScrollView> scrolls = all(dialog, NestedScrollView.class);
            assertFalse("Body is a bounded scroll view", scrolls.isEmpty());
            int cap55 = Math.round(
                    host.getResources().getDisplayMetrics().heightPixels * 0.55f);
            assertTrue("Body stays within the 55% cap", scrolls.get(0).getHeight() <= cap55);
            List<RadioButton> radios = all(dialog, RadioButton.class);
            assertEquals("One radio per choice plus follow-theme",
                    choices.length + 1, radios.size());
            TextView note = textContaining(dialog, host.getString(R.string.app_icon_note));
            assertNotNull("Note text present", note);
            assertAppFont(note, "chooser note");
            TextView label = textContaining(dialog, host.getString(expectedLabelRes));
            assertNotNull("Target label present", label);
            assertAppFont(label, "choice label");
            View row = rowForLabel(dialog, expectedLabelRes);
            assertNotNull("Target row present", row);
            assertTrue("Choice row keeps 48dp", row.getHeight() >= dp(48));
        });
        assertButton48(dialog, android.R.id.button2);

        View targetRow = rowForLabel(dialog, expectedLabelRes);
        instrumentation.runOnMainSync(() -> assertTrue(targetRow.performClick()));
        pollUntil(() -> expectedId.equals(LauncherIcons.selection(host)),
                "Selection persisted to " + expectedId);
        pollUntil(() -> {
            RadioButton radio = radioForLabel(dialog, expectedLabelRes);
            return radio != null && radio.isChecked();
        }, "Target radio checked after pick");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    private RadioButton radioForLabel(View dialog, int labelRes) {
        View row = rowForLabel(dialog, labelRes);
        if (row == null) return null;
        List<RadioButton> radios = all(row, RadioButton.class);
        return radios.isEmpty() ? null : radios.get(0);
    }

    private View rowForLabel(View dialog, int labelRes) {
        String label = host.getString(labelRes);
        for (TextView text : all(dialog, TextView.class)) {
            if (label.contentEquals(text.getText())) {
                View current = text;
                while (current.getParent() instanceof View parent
                        && !(parent instanceof android.widget.ScrollView)
                        && !(parent instanceof NestedScrollView)) {
                    current = parent;
                    if (!all(current, RadioButton.class).isEmpty()) return current;
                }
                return current;
            }
        }
        return null;
    }

    private TextView textContaining(View root, String needle) {
        for (TextView text : all(root, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) {
                return text;
            }
        }
        return null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", attached[0]);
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
            View button = dialog.findViewById(id);
            return button != null && button.getHeight() >= dp(48) && isAppFont((TextView) button);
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
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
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
