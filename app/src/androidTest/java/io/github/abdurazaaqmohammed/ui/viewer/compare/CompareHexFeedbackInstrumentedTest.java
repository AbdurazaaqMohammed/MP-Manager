package io.github.abdurazaaqmohammed.ui.viewer.compare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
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

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareHexActivity;

/**
 * CompareHexActivity feedback routing: both former
 * `Extensions.showMessage` sites (too-many-filter-rows guard,
 * invalid-goto-offset guard) now route through `MpFeedback` helpers.
 * This layout has no bottom bar, so presentation falls back to Toast
 * (or a Snackbar above a visible IME); legs assert the observable
 * contracts — both helper overloads completing with the activity
 * alive, and the real goto dialog's invalid-offset OK click
 * completing through its feedback site. Summary/empty labels resolve
 * the `colorOnSurfaceVariant` token.
 */
@SdkSuppress(minSdkVersion = 29)
public class CompareHexFeedbackInstrumentedTest {

    private static final String MARKER = "probe-compare-hex-marker";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File left;
    private File right;
    private CompareHexActivity host;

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
        left = File.createTempFile("hex-feedback-left-", ".bin", context.getCacheDir());
        right = File.createTempFile("hex-feedback-right-", ".bin", context.getCacheDir());
        try (FileOutputStream out = new FileOutputStream(left)) {
            out.write("0123456789abcdef".getBytes(StandardCharsets.UTF_8));
        }
        try (FileOutputStream out = new FileOutputStream(right)) {
            out.write("0123456789abcdeX".getBytes(StandardCharsets.UTF_8));
        }
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (CompareHexActivity) instrumentation.startActivitySync(
                new Intent(context, CompareHexActivity.class)
                        .putExtra("file1", left.getAbsolutePath())
                        .putExtra("file2", right.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> {
            try {
                Field result = CompareHexActivity.class.getDeclaredField("result");
                result.setAccessible(true);
                return result.get(host) != null;
            } catch (Exception e) {
                return false;
            }
        }, "Hex comparison loaded");
    }

    @Test public void summaryLabelsUseOnSurfaceVariantToken() throws Exception {
        instrumentation.runOnMainSync(() -> {
            int token = MaterialColors.getColor(host,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
            TextView detail = host.findViewById(R.id.hex_diff_detail);
            assertNotNull("Hex detail present", detail);
            assertEquals("Detail uses colorOnSurfaceVariant token",
                    token, detail.getCurrentTextColor());
            TextView empty = host.findViewById(R.id.hex_diff_empty);
            assertNotNull("Hex empty label present", empty);
            assertEquals("Empty label uses colorOnSurfaceVariant token",
                    token, empty.getCurrentTextColor());
        });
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
        if (left != null) left.delete();
        if (right != null) right.delete();
    }

    @Test public void feedbackHelpersComplete() throws Exception {
        Method byText = CompareHexActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = CompareHexActivity.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(host, MARKER);
                byRes.invoke(host, R.string.hex_diff_offset_invalid);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void gotoInvalidOffsetCompletes() throws Exception {
        Method showGoto = CompareHexActivity.class.getDeclaredMethod("showGotoDialog");
        showGoto.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                showGoto.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        instrumentation.waitForIdleSync();
        View dialog = pollDialog(context.getString(R.string.hex_diff_goto), 30_000);
        assertNotNull("Goto dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            List<EditText> inputs = all(dialog, EditText.class);
            assertTrue("Offset fields present", inputs.size() >= 2);
            inputs.get(0).setText("zz");
            inputs.get(1).setText("");
            View ok = dialog.findViewById(android.R.id.button1);
            assertNotNull("OK button present", ok);
            assertTrue("OK click handled", ok.performClick());
        });
        instrumentation.waitForIdleSync();
        Thread.sleep(400);
        assertTrue("Activity still alive after invalid-offset feedback", !host.isDestroyed());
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
