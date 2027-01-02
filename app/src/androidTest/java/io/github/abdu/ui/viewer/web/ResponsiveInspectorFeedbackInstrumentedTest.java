package io.github.abdu.ui.viewer.web;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.viewer.web.ResponsiveInspectorActivity;

/**
 * ResponsiveInspectorActivity feedback routing (Wave F): the single
 * raw `Toast.makeText` site (project-load failure post) now routes
 * through an `MpFeedback` helper. This layout has no bottom bar, so
 * presentation falls back to Toast; the leg asserts the observable
 * contract — the helper completing on the real launched screen,
 * including a null exception message returning silently. The
 * load-failure leg needs a project whose workspace preparation throws
 * and is not driven here.
 */
@SdkSuppress(minSdkVersion = 29)
public class ResponsiveInspectorFeedbackInstrumentedTest {

    private static final String MARKER = "probe-responsive-inspector-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private ResponsiveInspectorActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (ResponsiveInspectorActivity) instrumentation.startActivitySync(
                new Intent(context, ResponsiveInspectorActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.findViewById(R.id.ri_toolbar) != null, "Toolbar present");
    }

    @After public void tearDown() {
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

    @Test public void feedbackHelperCompletes() throws Exception {
        Method feedback = ResponsiveInspectorActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(host, MARKER);
                feedback.invoke(host, new Object[]{null});
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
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
