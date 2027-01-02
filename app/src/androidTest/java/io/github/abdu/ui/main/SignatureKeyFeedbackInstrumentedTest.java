package io.github.abdu.ui.main;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.CompoundButton;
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
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.signing.SignatureKeyDialog;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.app.ServiceLocator;

/**
 * SignatureKeyDialog feedback routing: every former `Extensions.showMessage`
 * site now routes through static `MpFeedback` helpers anchored at the host
 * bottom bar. Driven through the helper directly and through the real
 * `onSignatureOk` validation guards (no selection / invalid path), which
 * return false and keep the dialog open.
 */
@SdkSuppress(minSdkVersion = 29)
public class SignatureKeyFeedbackInstrumentedTest {

    private static final String MARKER = "probe-signature-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private io.github.abdu.domain.settings.main.AppSettingsPrefsPort prefsPort;
    private Map<String, ?> prefsBefore;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsPort = io.github.abdurazaaqmohammed.app.ServiceLocator.get().appSettingsPrefs();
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
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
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

    @Test public void feedbackHelperShowsAnchoredSnackbar() throws Exception {
        Method feedback = SignatureKeyDialog.class.getDeclaredMethod(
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

    @Test public void noSignatureSelectedGuardShowsFeedback() throws Exception {
        boolean proceeded = invokeOnSignatureOk("", null);
        assertFalse("Empty selection keeps the dialog open", proceeded);
        pollUntil(() -> findTextInHost(
                        context.getString(R.string.no_signature_selected)) != null,
                "No-signature feedback shown");
    }

    @Test public void invalidPathGuardShowsFeedback() throws Exception {
        boolean proceeded = invokeOnSignatureOk("/nonexistent/probe.keystore", null);
        assertFalse("Invalid path keeps the dialog open", proceeded);
        pollUntil(() -> findTextInHost(
                        context.getString(R.string.signing_key_file_missing, "/nonexistent/probe.keystore")) != null,
                "Invalid-path feedback shown");
    }

    private boolean invokeOnSignatureOk(String pathText, String picked) throws Exception {
        AtomicReference<Boolean> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                AutoCompleteTextView actv = new AutoCompleteTextView(host);
                actv.setText(pathText);
                TextView passwordEt = new TextView(host);
                passwordEt.setText("");
                TextView signedBy = new TextView(host);
                signedBy.setText("Probe");
                Method method = SignatureKeyDialog.class.getDeclaredMethod("onSignatureOk",
                        androidx.appcompat.app.AppCompatActivity.class,
                        io.github.abdu.domain.settings.main.AppSettingsPrefsPort.class,
                        AutoCompleteTextView.class, TextView.class, CompoundButton.class,
                        CompoundButton.class, CompoundButton.class, CompoundButton.class,
                        CompoundButton.class, CompoundButton.class, CompoundButton.class,
                        TextView.class, String[].class, File.class, boolean.class);
                method.setAccessible(true);
                result.set((Boolean) method.invoke(null, host, prefsPort, actv, passwordEt,
                        new CheckBox(host), new CheckBox(host), new CheckBox(host),
                        new CheckBox(host), new CheckBox(host), new CheckBox(host),
                        new CheckBox(host), signedBy, new String[]{picked},
                        new File(context.getCacheDir(), "probe.apk"), false));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        instrumentation.waitForIdleSync();
        return result.get();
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
