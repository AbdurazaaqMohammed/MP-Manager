package io.github.abdurazaaqmohammed.feature.system.ocr;

import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.system.ocr.ScreenOcrActivity;
import io.github.abdurazaaqmohammed.ui.system.ocr.ScreenOcrActivity;

/**
 * ScreenOcrActivity feedback routing: every former
 * `Extensions.showMessage` site (capture cancelled/failed, image
 * error, copied pre-API33, no-action-app) now routes through
 * `MpFeedback` helpers. This layout has no bottom bar, so
 * presentation falls back to Toast (or a Snackbar above a visible
 * IME); legs assert both helper overloads completing with the
 * activity alive, and the real smart-action no-handler click
 * completing through its feedback site.
 */
@SdkSuppress(minSdkVersion = 29)
public class ScreenOcrFeedbackInstrumentedTest {

    private static final String MARKER = "probe-screen-ocr-marker";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private ScreenOcrActivity host;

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
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (ScreenOcrActivity) instrumentation.startActivitySync(
                new Intent(context, ScreenOcrActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.findViewById(R.id.ocr_toolbar) != null, "OCR toolbar present");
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
        Method byText = ScreenOcrActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = ScreenOcrActivity.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(host, MARKER);
                byRes.invoke(host, R.string.ocr_no_action_app);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void smartActionNoHandlerCompletes() throws Exception {
        Method smartAction = ScreenOcrActivity.class.getDeclaredMethod(
                "smartAction", int.class, String.class, Intent.class);
        smartAction.setAccessible(true);
        Intent bogus = new Intent(Intent.ACTION_VIEW, Uri.parse("probe-no-handler://x"));
        instrumentation.runOnMainSync(() -> {
            try {
                // smartActions is built lazily with the result UI; seed it
                // the way that path does before invoking the action.
                java.lang.reflect.Field field = ScreenOcrActivity.class.getDeclaredField("smartActions");
                field.setAccessible(true);
                if (field.get(host) == null) {
                    field.set(host, new com.google.android.material.chip.ChipGroup(host));
                }
                smartAction.invoke(host, R.string.ocr_open_link, "probe", bogus);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        instrumentation.waitForIdleSync();
        // Click the chip that was just added; its handler is absent, so
        // the click completes through the no-action-app feedback site.
        instrumentation.runOnMainSync(() -> {
            View chip = null;
            try {
                java.lang.reflect.Field field = ScreenOcrActivity.class.getDeclaredField("smartActions");
                field.setAccessible(true);
                ViewGroup actions = (ViewGroup) field.get(host);
                if (actions != null && actions.getChildCount() > 0) {
                    chip = actions.getChildAt(actions.getChildCount() - 1);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            assertTrue("Smart chip present", chip != null);
            chip.performClick();
        });
        Thread.sleep(400);
        assertTrue("Activity still alive after no-handler feedback", !host.isDestroyed());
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
