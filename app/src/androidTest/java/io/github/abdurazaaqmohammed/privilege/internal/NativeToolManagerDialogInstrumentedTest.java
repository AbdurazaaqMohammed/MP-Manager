package io.github.abdurazaaqmohammed.privilege.internal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import android.widget.EditText;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * NativeToolManager prompt dialogs (Wave A common utilities): the
 * missing-pack consent dialog and the custom pack-server URL dialog on
 * shared construction, with the ReadyCallback error contracts preserved
 * (cancel -> op_cancelled, URL saved -> url_saved_reopen). The download
 * progress dialog shares the construction but starts real network work.
 */
@SdkSuppress(minSdkVersion = 29)
public class NativeToolManagerDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Force the missing-pack branch deterministically. The bundled JNI
        // library makes ensureJpegtran short-circuit, so the dialog contract
        // test calls ensurePacks directly (see the test bodies below).
        prefs.edit().remove("native_tools_url").commit();
        File packDir = new File(new File(context.getFilesDir(), "native"),
                "native-" + NativeToolManager.deviceAbi());
        File marker = new File(packDir, "pack.version");
        if (marker.exists()) marker.delete();
        fontFile = new File(context.getCacheDir(), "native-tools-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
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
        if (fontFile != null) fontFile.delete();
    }

    @Test public void consentCancelAndSetUrlRoundTrip() throws Exception {
        AtomicReference<String> error = new AtomicReference<>();
        AtomicReference<Boolean> ready = new AtomicReference<>(false);
        NativeToolManager.ReadyCallback callback = new NativeToolManager.ReadyCallback() {
            @Override public void onReady() {
                ready.set(true);
            }

            @Override public void onError(String message) {
                error.set(message);
            }
        };

        // Cancel leg: consent dialog chrome + op_cancelled callback.
        // ensureJpegtran short-circuits on the bundled JNI library, so
        // drive the prompt builder (ensurePacks) directly.
        instrumentation.runOnMainSync(() -> NativeToolManager.ensurePacks(host,
                new String[]{"native-" + NativeToolManager.deviceAbi() + ".zip"},
                new String[]{"native-" + NativeToolManager.deviceAbi()}, 4, callback));
        View consent = pollByTitle(host.getString(R.string.native_required), 30_000);
        assertNotNull("Consent dialog shown", consent);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(consent.findViewById(androidx.appcompat.R.id.alertTitle),
                    "consent title");
            TextView message = consent.findViewById(android.R.id.message);
            assertNotNull("Consent message", message);
            assertTrue("Message carries the approx size",
                    message.getText().toString().contains("12"));
            assertAppFont(message, "consent message");
            TextView download = consent.findViewById(android.R.id.button1);
            assertEquals(host.getString(R.string.download), download.getText().toString());
            assertAppFont(download, "download action");
            TextView cancel = consent.findViewById(android.R.id.button2);
            assertEquals(host.getString(android.R.string.cancel), cancel.getText().toString());
            assertAppFont(cancel, "consent cancel");
            TextView setUrl = consent.findViewById(android.R.id.button3);
            assertEquals(host.getString(R.string.set_url), setUrl.getText().toString());
            assertAppFont(setUrl, "set-url action");
        });
        assertButton48(consent, android.R.id.button1);
        assertButton48(consent, android.R.id.button2);
        assertButton48(consent, android.R.id.button3);
        clickButton(consent, android.R.id.button2);
        awaitDetached(consent);
        pollUntil(() -> host.getString(R.string.op_cancelled).equals(error.get()),
                "Cancel reports op_cancelled");
        assertFalse("Not ready after cancel", ready.get());

        // Set-URL leg: neutral action opens the URL dialog; OK persists
        // the custom URL and reports url_saved_reopen.
        error.set(null);
        instrumentation.runOnMainSync(() -> NativeToolManager.ensurePacks(host,
                new String[]{"native-" + NativeToolManager.deviceAbi() + ".zip"},
                new String[]{"native-" + NativeToolManager.deviceAbi()}, 4, callback));
        View consent2 = pollByTitle(host.getString(R.string.native_required), 30_000);
        assertNotNull("Consent dialog reshown", consent2);
        clickButton(consent2, android.R.id.button3);
        View urlDialog = pollByTitle(host.getString(R.string.native_pack_server), 30_000);
        assertNotNull("Set-URL dialog shown", urlDialog);
        pollUntil(() -> !all(urlDialog, TextInputLayout.class).isEmpty()
                && all(urlDialog, TextInputLayout.class).get(0).getEditText() != null
                && all(urlDialog, TextInputLayout.class).get(0).getHeight() > 0,
                "URL field laid out");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(urlDialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "url title");
            assertAppFont(urlDialog.findViewById(android.R.id.message), "url message");
            TextInputLayout field = all(urlDialog, TextInputLayout.class).get(0);
            CharSequence placeholder = field.getPlaceholderText();
            assertTrue("Placeholder carries the default base URL",
                    placeholder != null && placeholder.toString()
                            .contains("native-tools-v1"));
            EditText input = field.getEditText();
            assertEquals("Preset is empty (pref cleared)",
                    "", input.getText().toString());
            assertAppFont(input, "url input");
            input.setText("https://example.com/packs");
        });
        assertButton48(urlDialog, android.R.id.button1);
        assertButton48(urlDialog, android.R.id.button2);
        clickButton(urlDialog, android.R.id.button1);
        awaitDetached(urlDialog);
        pollUntil(() -> "https://example.com/packs".equals(
                prefs.getString("native_tools_url", "")), "Custom URL persisted");
        pollUntil(() -> host.getString(R.string.url_saved_reopen).equals(error.get()),
                "URL save reports url_saved_reopen");
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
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
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", attached[0]);
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertButton48(View dialog, int id) throws Exception {
        pollUntil(() -> {
            View button = dialog.findViewById(id);
            return button != null && button.getHeight() >= dp(48) && isAppFont((TextView) button);
        }, "Button keeps 48dp + app font: " + id);
    }

    private boolean isAppFont(TextView view) {
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        if (font == null || view == null) return false;
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        return android.graphics.Typeface.create(font, style).equals(actual);
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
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
