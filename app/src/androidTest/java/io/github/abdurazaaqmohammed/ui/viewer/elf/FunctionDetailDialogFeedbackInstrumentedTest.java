package io.github.abdurazaaqmohammed.ui.viewer.elf;

import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.INSTRUMENTATION;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.delete;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.elf;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.workspace;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import androidx.appcompat.widget.Toolbar;
import androidx.preference.PreferenceManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReActivity;
import io.github.abdurazaaqmohammed.ui.viewer.elf.FunctionDetailDialog;

/**
 * FunctionDetailDialog feedback routing (Wave F): the single raw `Toast.makeText`
 * site (copied confirmation behind the function-detail copy action) now
 * routes through a static `MpFeedback` helper that unwraps the context
 * to the hosting activity (Toast fallback preserved for non-activity
 * contexts). Driven legs: the reflective `copy` path and the
 * `feedback` helper itself complete on the real launched NativeRe
 * host with the activity alive. The full function-detail dialog drive
 * needs a decoded function and is not driven here.
 */
public class FunctionDetailDialogFeedbackInstrumentedTest {

    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File dir;
    private NativeReActivity host;

    @Before public void setUp() throws Exception {
        context = INSTRUMENTATION.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        INSTRUMENTATION.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        INSTRUMENTATION.runOnMainSync(AppFont::invalidate);
        dir = workspace();
        File staged = elf(dir, "libsample.so", 0x1000);
        host = (NativeReActivity) INSTRUMENTATION.startActivitySync(
                NativeReActivity.intent(context, staged, staged, null, null)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
        INSTRUMENTATION.waitForIdleSync();
        pollUntil(() -> first(host.getWindow().getDecorView(), Toolbar.class) != null,
                "Toolbar present");
    }

    @After public void tearDown() {
        try {
            if (host != null && !host.isDestroyed()) {
                INSTRUMENTATION.runOnMainSync(host::finish);
                INSTRUMENTATION.waitForIdleSync();
            }
        } finally {
            host = null;
            if (prefsBefore != null) {
                INSTRUMENTATION.runOnMainSync(() -> {
                    restore(prefs, prefsBefore);
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                });
            }
            delete(dir);
        }
    }

    @Test public void copyLegCompletes() throws Exception {
        Method copy = FunctionDetailDialog.class.getDeclaredMethod("copy", Context.class, String.class);
        copy.setAccessible(true);
        INSTRUMENTATION.runOnMainSync(() -> {
            try {
                copy.invoke(null, host, "probe-function-detail-export");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive after copy feedback", !host.isDestroyed());
    }

    @Test public void feedbackHelperCompletes() throws Exception {
        Method feedback = FunctionDetailDialog.class.getDeclaredMethod(
                "feedback", Context.class, int.class);
        feedback.setAccessible(true);
        INSTRUMENTATION.runOnMainSync(() -> {
            try {
                feedback.invoke(null, host, R.string.copied);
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
            INSTRUMENTATION.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(150);
        }
        boolean[] ok = {false};
        INSTRUMENTATION.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private static <T extends View> T first(View root, Class<T> type) {
        if (root == null) return null;
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = first(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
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
