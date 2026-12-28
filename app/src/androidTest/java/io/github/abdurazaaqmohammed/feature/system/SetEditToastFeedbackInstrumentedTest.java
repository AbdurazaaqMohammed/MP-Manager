package io.github.abdurazaaqmohammed.feature.system;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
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
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity;
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity;

/**
 * SetEditActivity Toast tail: the three remaining raw `Toast.makeText`
 * sites (edit-dialog copy-key/copy-value confirmations, add-dialog
 * empty-key guard) now route through the activity's existing
 * `MpFeedback` helpers, following the in-dialog activity-anchored
 * precedent (dialogs stay open for the copy buttons; the add dialog's
 * positive button dismisses as it validates). The empty-key literal is
 * localized as `setedit_key_empty` en+zh+ar. Driven legs: the real
 * edit dialog's Copy Key button shows the copied feedback, and the
 * real add dialog with an emptied key shows the key-empty feedback.
 */
@SdkSuppress(minSdkVersion = 29)
public class SetEditToastFeedbackInstrumentedTest {

    private static final String WARNED = "pref_warned_setedit_danger";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences seteditPrefs;
    private SetEditActivity host;
    private final ConcurrentLinkedQueue<String> toastTexts = new ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so the activity never blocks on a su grant
        // dialog; warned flag skips the opening safety warning.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putBoolean(WARNED, true)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        seteditPrefs = context.getSharedPreferences("setedit_prefs", Context.MODE_PRIVATE);
        seteditPrefs.edit().clear().commit();
        instrumentation.runOnMainSync(AppFont::invalidate);
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
        host = (SetEditActivity) instrumentation.startActivitySync(
                new Intent(context, SetEditActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost(context.getString(R.string.overview)) != null,
                "Settings overview loaded");
    }

    @After public void tearDown() throws Exception {
        dismissDialogs();
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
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
    }

    @Test public void editDialogCopyKeyShowsCopiedFeedback() throws Exception {
        toastTexts.clear();
        Method showEdit = SetEditActivity.class.getDeclaredMethod(
                "showEditDialog", SetEditActivity.SettingEntry.class);
        showEdit.setAccessible(true);
        SetEditActivity.SettingEntry entry = new SetEditActivity.SettingEntry(
                SetEditActivity.SettingType.GLOBAL, "probe_key", "probe_value");
        instrumentation.runOnMainSync(() -> {
            try {
                showEdit.invoke(host, entry);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View copyKey = pollWindows(() -> findButtonContaining("Copy Key"), "Copy Key button shown");
        instrumentation.runOnMainSync(copyKey::performClick);
        assertFeedbackShown(context.getString(R.string.copied));
        dismissDialogs();
    }

    @Test public void addDialogEmptyKeyShowsFeedback() throws Exception {
        toastTexts.clear();
        Method showAdd = SetEditActivity.class.getDeclaredMethod("showAddDialog");
        showAdd.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                showAdd.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String title = context.getString(R.string.add_setting);
        View dialogRoot = pollWindows(() -> findWindowWithText(title), "Add dialog shown");
        View positive = dialogRoot.findViewById(android.R.id.button1);
        assertNotNull("Save button present", positive);
        instrumentation.runOnMainSync(positive::performClick);
        assertFeedbackShown(context.getString(R.string.setedit_key_empty));
    }

    private void assertFeedbackShown(String expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 4_000;
        boolean[] seen = {false};
        while (SystemClock.uptimeMillis() < deadline && !seen[0]) {
            seen[0] = toastTexts.contains(expected) || snackbarShown(expected);
            if (!seen[0]) Thread.sleep(200);
        }
        assertTrue("Feedback shown via MpFeedback: " + expected, seen[0]);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private boolean snackbarShown(String expected) {
        boolean[] found = {false};
        instrumentation.runOnMainSync(() -> {
            View decor = host.getWindow().getDecorView();
            for (TextView text : all(decor, TextView.class)) {
                if (text.getText() != null && expected.contentEquals(text.getText())) {
                    found[0] = true;
                    return;
                }
            }
        });
        return found[0];
    }

    private View pollWindows(java.util.function.Supplier<View> finder, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        View found = finder.get();
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(200);
            found = finder.get();
        }
        assertNotNull(what, found);
        return found;
    }

    private View findButtonContaining(String part) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root == host.getWindow().peekDecorView()) continue;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null && candidate.getText().toString().contains(part)
                        && candidate.isClickable()) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private View findWindowWithText(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root == host.getWindow().peekDecorView()) continue;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    return root;
                }
            }
        }
        return null;
    }

    private void dismissDialogs() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 2_000;
        while (SystemClock.uptimeMillis() < deadline) {
            View cancel = null;
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == host.getWindow().peekDecorView()) continue;
                cancel = root.findViewById(android.R.id.button2);
                if (cancel != null) break;
            }
            if (cancel != null) {
                View button = cancel;
                instrumentation.runOnMainSync(button::performClick);
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(150);
        }
    }

    private TextView findTextInHost(String text) {
        for (TextView candidate : all(host.getWindow().getDecorView(), TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
            }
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
            Thread.sleep(150);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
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
