package io.github.abdu.ui.editor.dex.fragment;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import androidx.preference.Preference;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.editor.dex.activity.SettingsActivity;
import io.github.abdu.ui.editor.dex.fragment.SettingsFragment;

/**
 * Dex-editor SettingsFragment feedback routing: all six
 * `Extensions.showMessage` sites (API-key validation, website
 * fallback, model refresh guards/results) now route through
 * `MpFeedback` helpers. The host settings layout has no bottom bar,
 * so presentation falls back to Toast; legs assert the observable
 * contracts — both helper overloads completing on the real launched
 * screen, the empty-API-key validation guard returning false through
 * its migrated site, and the model-refresh guard returning through
 * its migrated site with no key configured.
 */
@SdkSuppress(minSdkVersion = 29)
public class DexSettingsFragmentFeedbackInstrumentedTest {

    private static final String MARKER = "probe-dex-settings-marker";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences editorPrefs;
    private Map<String, ?> editorPrefsBefore;
    private SettingsActivity host;
    private SettingsFragment fragment;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        editorPrefs = context.getSharedPreferences("editor_prefs", Context.MODE_PRIVATE);
        editorPrefsBefore = new HashMap<>(editorPrefs.getAll());
        // Non-root startup so the activity never blocks on a su grant dialog;
        // empty API key so the real model-refresh guard leg returns locally.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .remove("gemini_api_key")
                .commit()));
        instrumentation.runOnMainSync(() -> assertTrue(editorPrefs.edit()
                .remove("gemini_api_key")
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (SettingsActivity) instrumentation.startActivitySync(
                new Intent(context, SettingsActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        AtomicReference<SettingsFragment> found = new AtomicReference<>();
        pollUntil(() -> {
            for (androidx.fragment.app.Fragment candidate
                    : host.getSupportFragmentManager().getFragments()) {
                if (candidate instanceof SettingsFragment settings) {
                    found.set(settings);
                    return true;
                }
            }
            return false;
        }, "Settings fragment attached");
        fragment = found.get();
        assertNotNull("Settings fragment present", fragment);
        pollUntil(() -> fragment.findPreference("gemini_api_key") != null,
                "API key preference present");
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
                if (editorPrefs != null) restore(editorPrefs, editorPrefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
    }

    @Test public void feedbackHelpersComplete() throws Exception {
        Method byText = SettingsFragment.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byActivity = SettingsFragment.class.getDeclaredMethod(
                "feedback", Activity.class, CharSequence.class);
        byActivity.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(fragment, MARKER);
                byActivity.invoke(null, host, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void emptyApiKeyValidationReturnsFalse() throws Exception {
        Preference apiKey = fragment.findPreference("gemini_api_key");
        assertNotNull("API key preference present", apiKey);
        Method validate = SettingsFragment.class.getDeclaredMethod(
                "validateAndSetApiKey", Preference.class, String.class);
        validate.setAccessible(true);
        boolean[] accepted = {true};
        instrumentation.runOnMainSync(() -> {
            try {
                accepted[0] = (Boolean) validate.invoke(fragment, apiKey, "");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertTrue("Empty API key rejected by the real guard", !accepted[0]);
        Thread.sleep(400);
        assertTrue("Activity still alive after guard feedback", !host.isDestroyed());
    }

    @Test public void refreshWithoutApiKeyReturns() throws Exception {
        Method refresh = SettingsFragment.class.getDeclaredMethod("refreshGeminiModels");
        refresh.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                refresh.invoke(fragment);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive after refresh guard feedback", !host.isDestroyed());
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
