package io.github.abdurazaaqmohammed.feature.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import com.google.android.material.color.MaterialColors;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity;
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity;

/**
 * SetEditActivity feedback routing: every former `Extensions.showMessage`
 * site now routes through `MpFeedback` helpers. This layout has no
 * bottom bar, so feedback presents as a Toast; legs assert the
 * observable contracts — both helper overloads completing with the
 * activity alive, the favorite-toggle outcomes, and the system-property
 * delete guard returning without a dialog.
 */
@SdkSuppress(minSdkVersion = 29)
public class SetEditFeedbackInstrumentedTest {

    private static final String MARKER = "probe-setedit-marker";
    private static final String WARNED = "pref_warned_setedit_danger";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences seteditPrefs;
    private SetEditActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so the activity never blocks on a su grant
        // dialog; warned flag skips the opening safety warning and loads
        // the page directly (same setup as SetEditPageInstrumentedTest).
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
        host = (SetEditActivity) instrumentation.startActivitySync(
                new Intent(context, SetEditActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost(context.getString(R.string.overview)) != null,
                "Settings overview loaded");
    }

    @After public void tearDown() throws Exception {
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
        if (seteditPrefs != null) seteditPrefs.edit().clear().commit();
    }

    @Test public void safetyWarningMessageUsesOnSurfaceToken() throws Exception {
        instrumentation.runOnMainSync(() -> {
            View warning = LayoutInflater.from(host).inflate(
                    R.layout.dialog_safety_warning, null);
            TextView message = warning.findViewById(R.id.tvWarningMessage);
            assertNotNull("Warning message present", message);
            assertEquals("Warning message uses colorOnSurface token",
                    MaterialColors.getColor(host,
                            com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                    message.getCurrentTextColor());
        });
    }

    @Test public void feedbackHelpersCompleteWithoutDialog() throws Exception {
        Method byText = SetEditActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = SetEditActivity.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(host, MARKER);
                byRes.invoke(host, R.string.saved);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertFalse("Feedback helpers show no dialog", hasDialogWindow());
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void toggleFavoriteFeedbackCompletes() throws Exception {
        Method toggle = SetEditActivity.class.getDeclaredMethod(
                "toggleFavorite", SetEditActivity.SettingEntry.class);
        toggle.setAccessible(true);
        SetEditActivity.SettingEntry entry = new SetEditActivity.SettingEntry(
                SetEditActivity.SettingType.GLOBAL, "probe.key", "1");
        instrumentation.runOnMainSync(() -> {
            try {
                toggle.invoke(host, entry);
                toggle.invoke(host, entry);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertFalse("Favorite-toggle feedback shows no dialog", hasDialogWindow());
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void propDeleteGuardShowsNoDialog() throws Exception {
        Method delete = SetEditActivity.class.getDeclaredMethod(
                "deleteSetting", SetEditActivity.SettingEntry.class);
        delete.setAccessible(true);
        SetEditActivity.SettingEntry prop = new SetEditActivity.SettingEntry(
                SetEditActivity.SettingType.PROP, "ro.probe", "1");
        instrumentation.runOnMainSync(() -> {
            try {
                delete.invoke(host, prop);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertFalse("Prop-delete guard shows no dialog", hasDialogWindow());
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private boolean hasDialogWindow() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown()
                    || root == host.getWindow().peekDecorView()) continue;
            if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null) return true;
        }
        return false;
    }

    private TextView findTextInHost(String text) {
        View decor = host.getWindow().getDecorView();
        for (TextView candidate : all(decor, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
            }
        }
        return null;
    }

    @Test public void searchTextRestoredAcrossRecreation() throws Exception {
        Field etSearchField = SetEditActivity.class.getDeclaredField("etSearch");
        etSearchField.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                ((EditText) etSearchField.get(host)).setText("probe-search");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                SetEditActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            SetEditActivity restored = (SetEditActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("SetEdit recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        long deadline = SystemClock.uptimeMillis() + 15_000;
        boolean[] restoredOk = {false};
        while (SystemClock.uptimeMillis() < deadline && !restoredOk[0]) {
            instrumentation.runOnMainSync(() -> {
                try {
                    EditText search = (EditText) etSearchField.get(host);
                    restoredOk[0] = search != null && search.getText() != null
                            && "probe-search".contentEquals(search.getText());
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            if (!restoredOk[0]) Thread.sleep(200);
        }
        assertTrue("Search text restored across recreation", restoredOk[0]);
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
