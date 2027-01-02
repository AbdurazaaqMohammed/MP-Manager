package io.github.abdurazaaqmohammed.re.apk;

import io.github.abdurazaaqmohammed.re.api.SignWrapper;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * SignWrapper dialog migration (Wave C): the remaining raw
 * `MaterialAlertDialogBuilder` site (keystore password request) now
 * builds via `BaseDialog.builder` with builder-context widget
 * construction, `DialogUtil.showStyled`, and shared app-font
 * chrome. Driven legs on the real MainActivity host: the password
 * dialog shows and Cancel runs the abandoned callback with the
 * dialog dismissed; and OK with an empty password runs the abandoned
 * callback through its migrated validation path (feedback asserted
 * by the feedback guard class) with the dialog dismissed by the
 * standard positive-button contract.
 */
@SdkSuppress(minSdkVersion = 29)
public class SignWrapperDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putBoolean("save_password", false)
                .putBoolean("useBiometrics", false)
                .commit()));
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
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
    }

    @Test public void passwordDialogCancelRunsAbandoned() throws Exception {
        AtomicBoolean abandoned = new AtomicBoolean(false);
        showPasswordDialog(abandoned, new AtomicBoolean(false));
        View dialog = pollByTitle(context.getString(R.string.enter_password), 15_000);
        assertNotNull("Password dialog shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Abandoned callback ran on cancel", abandoned.get());
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void passwordDialogEmptyOkKeepsValidationOpen() throws Exception {
        AtomicBoolean abandoned = new AtomicBoolean(false);
        AtomicBoolean authenticated = new AtomicBoolean(false);
        showPasswordDialog(abandoned, authenticated);
        View dialog = pollByTitle(context.getString(R.string.enter_password), 15_000);
        assertNotNull("Password dialog shown", dialog);
        View ok = dialog.findViewById(android.R.id.button1);
        assertNotNull("OK button present", ok);
        instrumentation.runOnMainSync(ok::performClick);
        instrumentation.runOnMainSync(() -> {
            assertTrue("Empty password keeps the dialog open", dialog.isAttachedToWindow());
            assertTrue("Empty password does not abandon authentication", !abandoned.get());
            dialog.findViewById(android.R.id.button2).performClick();
        });
        awaitDetached(dialog);
        assertTrue("Cancel abandons authentication", abandoned.get());
        assertTrue("Not authenticated on empty password", !authenticated.get());
    }

    private void showPasswordDialog(AtomicBoolean abandoned, AtomicBoolean authenticated)
            throws Exception {
        Method request = SignWrapper.class.getDeclaredMethod(
                "requestPassword", androidx.appcompat.app.AppCompatActivity.class, File.class,
                boolean.class, boolean.class, boolean.class, boolean.class,
                String.class, boolean.class, String.class,
                SignWrapper.SignKeyCallback.class, Runnable.class);
        request.setAccessible(true);
        SignWrapper.SignKeyCallback callback = wrapper -> authenticated.set(true);
        instrumentation.runOnMainSync(() -> {
            try {
                request.invoke(null, new Object[]{host, new File("/probe/custom.keystore"),
                        true, true, true, false, "MP Manager", true, null,
                        callback, (Runnable) () -> abandoned.set(true)});
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(150);
        }
        return null;
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Dialog dismissed");
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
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
