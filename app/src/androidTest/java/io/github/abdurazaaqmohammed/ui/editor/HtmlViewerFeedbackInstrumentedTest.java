package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.html.HtmlViewerActivity;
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
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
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

/**
 * HtmlViewerActivity feedback routing: every former
 * `Extensions.showMessage` site (cannot-open guard and load-error,
 * no-apps-found) now routes through `MpFeedback` helpers; the
 * `Extensions.dp2px` utility uses are unchanged. This layout has no
 * bottom bar, so presentation falls back to Toast (or a Snackbar
 * above a visible IME); legs assert the observable contracts — both
 * helper overloads completing with the activity alive, and the real
 * missing-file guard finishing through its feedback call.
 */
@SdkSuppress(minSdkVersion = 29)
public class HtmlViewerFeedbackInstrumentedTest {

    private static final String MARKER = "probe-html-viewer-marker";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fixture;
    private HtmlViewerActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so the activity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fixture = File.createTempFile("htmlviewer-feedback-", ".html", context.getCacheDir());
        try (FileOutputStream out = new FileOutputStream(fixture)) {
            out.write("<html><body>probe</body></html>".getBytes(StandardCharsets.UTF_8));
        }
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (HtmlViewerActivity) instrumentation.startActivitySync(
                new Intent(context, HtmlViewerActivity.class)
                        .putExtra(HtmlViewerActivity.EXTRA_PATH, fixture.getAbsolutePath())
                        .putExtra(HtmlViewerActivity.EXTRA_NAME, fixture.getName())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        View warning = pollDialog(context.getString(R.string.html_warning_title), 30_000);
        org.junit.Assert.assertNotNull("Security warning shown", warning);
        instrumentation.runOnMainSync(() ->
                warning.findViewById(android.R.id.button1).performClick());
        instrumentation.waitForIdleSync();
        pollUntil(() -> {
            try {
                Field accepted = HtmlViewerActivity.class.getDeclaredField("warningAccepted");
                accepted.setAccessible(true);
                return Boolean.TRUE.equals(accepted.get(host));
            } catch (Exception e) {
                return false;
            }
        }, "Warning accepted");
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
        if (fixture != null) fixture.delete();
    }

    @Test public void feedbackHelpersComplete() throws Exception {
        Method byText = HtmlViewerActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = HtmlViewerActivity.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(host, MARKER);
                byRes.invoke(host, R.string.no_apps_found);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void missingFileGuardFinishes() throws Exception {
        // The guard finishes in onCreate, before the activity ever resumes,
        // so startActivitySync never returns; observe the launch through an
        // activity monitor instead.
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                HtmlViewerActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> host.startActivity(
                new Intent(context, HtmlViewerActivity.class)
                        .putExtra(HtmlViewerActivity.EXTRA_PATH, "/probe-nonexistent.html")));
        android.app.Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("Missing-file activity launched", opened);
        pollUntil(() -> opened.isFinishing() || opened.isDestroyed(),
                "Missing-file launch finishes through its guard");
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            if (SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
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
