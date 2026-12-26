package io.github.abdurazaaqmohammed.feature.httpserv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.widget.EditText;

import androidx.preference.PreferenceManager;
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
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.network.http.HttpFileServerActivity;

/**
 * HttpFileServerActivity feedback routing (Wave F): all six raw
 * `Toast.makeText` sites (permission-denied notices, PIN regenerated,
 * server stopped, copied confirmations) now route through `MpFeedback`
 * helpers. The form layout has no bottom bar, so presentation falls
 * back to Toast; legs assert the observable contracts — both helper
 * overloads completing on the real launched panel, the real PIN-new
 * click regenerating the PIN through its migrated site, and the real
 * PIN-copy click completing through its migrated site.
 */
public class HttpFileServerFeedbackInstrumentedTest {

    private static final String MARKER = "probe-http-server-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private HttpFileServerActivity host;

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
        host = (HttpFileServerActivity) instrumentation.startActivitySync(
                new Intent(context, HttpFileServerActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.findViewById(R.id.httpServerPinNew) != null, "PIN-new button present");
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

    @Test public void feedbackHelpersComplete() throws Exception {
        Method byText = HttpFileServerActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = HttpFileServerActivity.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(host, MARKER);
                byRes.invoke(host, R.string.copied);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void pinNewClickRegeneratesPin() throws Exception {
        EditText pin = (EditText) host.findViewById(R.id.httpServerPin);
        instrumentation.runOnMainSync(() -> pin.setText("111111"));
        android.view.View pinNew = host.findViewById(R.id.httpServerPinNew);
        instrumentation.runOnMainSync(pinNew::performClick);
        Thread.sleep(400);
        String regenerated = pin.getText().toString();
        assertFalse("PIN regenerated through its click leg", "111111".equals(regenerated)
                || regenerated.isEmpty());
        assertTrue("Activity still alive after PIN-new feedback", !host.isDestroyed());
    }

    @Test public void pinCopyClickCompletes() throws Exception {
        EditText pin = (EditText) host.findViewById(R.id.httpServerPin);
        instrumentation.runOnMainSync(() -> pin.setText("482913"));
        android.view.View pinCopy = host.findViewById(R.id.httpServerPinCopy);
        instrumentation.runOnMainSync(pinCopy::performClick);
        Thread.sleep(400);
        assertTrue("Activity still alive after PIN-copy feedback", !host.isDestroyed());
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
