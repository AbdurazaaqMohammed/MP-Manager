package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputLayout;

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
import java.util.concurrent.ConcurrentLinkedQueue;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * XposedPatcherDialogs (Wave C, full flavor): main patch dialog on
 * BaseDialog with bounded scroll, signature-bypass single-choice with
 * pref persistence, and the profiles save/load/delete round-trip.
 * Patch execution itself (LSPatch engine) is out of scope.
 */
@SdkSuppress(minSdkVersion = 29)
public class XposedPatcherDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File fakeApk;
    private MainActivity host;
    private final ConcurrentLinkedQueue<String> toastTexts =
            new ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "xposed-patcher-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath())
                .remove("npatch_sigbypass")
                .remove("npatch_profiles").commit()));
        AppFont.invalidate();
        fakeApk = new File(context.getFilesDir(), "sample.apk");
        Files.write(fakeApk.toPath(), new byte[16]);
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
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
        if (fakeApk != null) fakeApk.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void mainDialogBypassAndProfilesRoundTrip() throws Exception {
        instrumentation.runOnMainSync(() ->
                new XposedPatcherDialogs(host, new DialogUtil(host), true)
                        .showDialog(fakeApk, "sample.apk"));
        View dialog = pollByTitle(host.getString(R.string.npatch_title, "sample.apk"), 30_000);
        assertNotNull("Patch dialog shown", dialog);
        pollUntil(() -> {
            View bypass = dialog.findViewById(R.id.npatch_sigbypass);
            return bypass != null && bypass.getHeight() >= dp(48);
        }, "Patch rows laid out at 48dp");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "patch title");
            List<NestedScrollView> scrolls = all(dialog, NestedScrollView.class);
            assertFalse("Body is a bounded scroll view", scrolls.isEmpty());
            int cap55 = Math.round(
                    host.getResources().getDisplayMetrics().heightPixels * 0.55f);
            assertTrue("Body stays within the 55% cap", scrolls.get(0).getHeight() <= cap55);
            TextView hint = textContaining(dialog, host.getString(R.string.npatch_hint));
            assertNotNull("Hint text present", hint);
            assertAppFont(hint, "patch hint");
            TextView patch = dialog.findViewById(android.R.id.button1);
            assertEquals(host.getString(R.string.npatch_patch), patch.getText().toString());
            assertAppFont(patch, "patch action");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);

        // Signature bypass single-choice persists the picked level.
        instrumentation.runOnMainSync(() -> assertTrue(
                dialog.findViewById(R.id.npatch_sigbypass).performClick()));
        View bypass = pollByTitle(host.getString(R.string.npatch_sigbypass_title), 30_000);
        assertNotNull("Bypass chooser shown", bypass);
        pollUntil(() -> firstList(bypass) != null
                && firstList(bypass).getChildCount() >= 4, "Bypass rows laid out");
        clickListItem(bypass, 1);
        pollUntil(() -> prefs.getInt("npatch_sigbypass", -1) == 1,
                "Bypass level persisted");
        clickButton(bypass, android.R.id.button2);
        awaitDetached(bypass);

        // Profiles: empty state, save round-trip, load, delete.
        instrumentation.runOnMainSync(() -> assertTrue(
                dialog.findViewById(R.id.npatch_profiles).performClick()));
        View profiles = pollByTitle(host.getString(R.string.npatch_profiles), 30_000);
        assertNotNull("Profiles dialog shown", profiles);
        pollUntil(() -> textContaining(profiles, host.getString(R.string.npatch_profile_none))
                != null, "Empty-profiles text visible");
        clickButton(profiles, android.R.id.button3); // Save current as new profile
        awaitDetached(profiles);

        View savePrompt = pollByTitle(host.getString(R.string.npatch_profile_save), 30_000);
        assertNotNull("Save-profile prompt shown", savePrompt);
        pollUntil(() -> !all(savePrompt, TextInputLayout.class).isEmpty()
                && all(savePrompt, TextInputLayout.class).get(0).getHeight() > 0,
                "Profile name field laid out");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(savePrompt.findViewById(androidx.appcompat.R.id.alertTitle),
                    "save-profile title");
            TextInputLayout field = all(savePrompt, TextInputLayout.class).get(0);
            assertEquals(host.getString(R.string.npatch_profile_name),
                    String.valueOf(field.getHint()));
            assertAppFont(field.getEditText(), "profile name input");
            field.getEditText().setText("My Profile");
        });
        assertButton48(savePrompt, android.R.id.button1);
        clickButton(savePrompt, android.R.id.button1);
        awaitDetached(savePrompt);
        pollUntil(() -> prefs.getString("npatch_profiles", "").contains("My Profile"),
                "Profile persisted");
        pollUntil(() -> toastTexts.contains(
                        host.getString(R.string.npatch_profile_saved, "My Profile"))
                || decorTextShown(host.getString(R.string.npatch_profile_saved, "My Profile")),
                "Saved-profile feedback shown; toasts=" + toastTexts);

        // Reopen profiles: row present; long-press delete with cancel + confirm.
        instrumentation.runOnMainSync(() -> assertTrue(
                dialog.findViewById(R.id.npatch_profiles).performClick()));
        View profiles2 = pollByTitle(host.getString(R.string.npatch_profiles), 30_000);
        assertNotNull("Profiles dialog reshown", profiles2);
        pollUntil(() -> listRowContaining(profiles2, "My Profile") != null,
                "Saved profile row listed");
        longPressListRow(profiles2, "My Profile");
        View delete = pollByTitle("My Profile", 30_000);
        assertNotNull("Delete-profile confirmation shown", delete);
        clickButton(delete, android.R.id.button2);
        awaitDetached(delete);
        assertTrue("Cancel keeps the profile",
                prefs.getString("npatch_profiles", "").contains("My Profile"));

        longPressListRow(profiles2, "My Profile");
        View delete2 = pollByTitle("My Profile", 30_000);
        assertNotNull("Delete-profile confirmation reshown", delete2);
        clickButton(delete2, android.R.id.button1);
        awaitDetached(delete2);
        pollUntil(() -> !prefs.getString("npatch_profiles", "").contains("My Profile"),
                "Profile deleted from prefs");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    private void clickListItem(View dialog, int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = firstList(dialog);
            assertNotNull("Dialog list present", list);
            assertTrue(list.performItemClick(list.getChildAt(position), position, position));
        });
        instrumentation.waitForIdleSync();
    }

    private void longPressListRow(View dialog, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = firstList(dialog);
            assertNotNull("Dialog list present", list);
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                for (TextView candidate : all(row, TextView.class)) {
                    if (candidate.getText() != null
                            && candidate.getText().toString().contains(text)) {
                        assertTrue("Row long-click handled", row.performLongClick());
                        return;
                    }
                }
            }
            throw new AssertionError("List row not found containing: " + text);
        });
        instrumentation.waitForIdleSync();
    }

    private View listRowContaining(View dialog, String text) {
        ListView list = firstList(dialog);
        if (list == null) return null;
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            for (TextView candidate : all(row, TextView.class)) {
                if (candidate.getText() != null
                        && candidate.getText().toString().contains(text)) return row;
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

    private ListView firstList(View root) {
        List<ListView> lists = all(root, ListView.class);
        return lists.isEmpty() ? null : lists.get(0);
    }

    // Called from pollUntil's main-thread runnable: no nested sync.
    private boolean decorTextShown(String expected) {
        for (TextView text : all(host.getWindow().getDecorView(), TextView.class)) {
            if (text.getText() != null && expected.contentEquals(text.getText())) {
                return true;
            }
        }
        return false;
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
