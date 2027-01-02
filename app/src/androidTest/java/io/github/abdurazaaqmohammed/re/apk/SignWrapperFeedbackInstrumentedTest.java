package io.github.abdurazaaqmohammed.re.apk;

import io.github.abdurazaaqmohammed.re.api.SignWrapper;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * SignWrapper feedback routing: every former `Extensions.showMessage`
 * site (default-key failure, password-dialog guards, biometric
 * outcomes) now routes through static `MpFeedback` helpers anchored
 * at the host bottom bar. Driven through the shared helper directly
 * and through the real password-dialog empty guard (custom keystore
 * path, no saved/biometric password).
 */
@SdkSuppress(minSdkVersion = 29)
public class SignWrapperFeedbackInstrumentedTest {

    private static final String MARKER = "probe-sign-wrapper-marker";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private java.io.File keyFixture;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so MainActivity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.findViewById(R.id.bottomBar) != null, "Bottom bar present");
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (keyFixture != null) keyFixture.delete();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
    }

    @Test public void feedbackHelperShowsAnchoredSnackbar() throws Exception {
        Method feedback = SignWrapper.class.getDeclaredMethod(
                "feedback", androidx.appcompat.app.AppCompatActivity.class, CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(null, host, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(() -> findTextInHost(MARKER) != null, "Feedback Snackbar shown");
    }

    @Test public void emptyPasswordShowsFeedback() throws Exception {
        boolean[] abandoned = {false};
        keyFixture = java.io.File.createTempFile("sign-feedback-", ".keystore", context.getFilesDir());
        java.nio.file.Files.copy(io.github.abdurazaaqmohammed.util.io.FileUtils.getDebugKeystore(context).toPath(),
                keyFixture.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("keyPath", keyFixture.getAbsolutePath())
                .putBoolean("useBiometrics", false)
                .putBoolean("save_password", false)
                .commit()));
        instrumentation.runOnMainSync(() ->
                SignWrapper.requireAuth(host, sw -> { }, () -> abandoned[0] = true));
        instrumentation.waitForIdleSync();
        android.view.View dialog = pollDialog(context.getString(R.string.enter_password), 30_000);
        assertNotNull("Password dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            android.view.View ok = dialog.findViewById(android.R.id.button1);
            assertNotNull("OK button present", ok);
            assertTrue("OK click handled", ok.performClick());
        });
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost(context.getString(R.string.no_password_entered)) != null,
                "No-password feedback shown");
        assertTrue("Validation keeps authentication active", !abandoned[0]);
        instrumentation.runOnMainSync(() -> dialog.findViewById(android.R.id.button2).performClick());
        pollUntil(() -> abandoned[0], "Cancel abandons authentication");
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private android.view.View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (android.view.View root : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                android.widget.TextView candidate =
                        root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            if (SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private static android.app.Activity ownerActivity(android.view.View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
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
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(120);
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
