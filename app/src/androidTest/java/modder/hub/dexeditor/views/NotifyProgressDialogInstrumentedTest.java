package modder.hub.dexeditor.views;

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
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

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

import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import modder.hub.dexeditor.utils.Notify_MT;

/**
 * Shared Dex dialog helpers (Wave A common utilities): Notify_MT info
 * dialog on BaseDialog with selectable message and BadToken swallow,
 * AlertProgress/AlertCircularProgress on builder-context inflation with
 * app-font body texts.
 */
@SdkSuppress(minSdkVersion = 29)
public class NotifyProgressDialogInstrumentedTest {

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
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "notify-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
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

    @Test public void notifyDialogChromeAndSelectableMessage() throws Exception {
        instrumentation.runOnMainSync(() ->
                Notify_MT.Notify(host, "Assemble failed", "bad smali line 42", "Close"));
        View dialog = pollByTitle("Assemble failed", 30_000);
        assertNotNull("Notify dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "notify title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Notify message", message);
            assertEquals("bad smali line 42", String.valueOf(message.getText()));
            assertTrue("Message stays selectable", message.isTextSelectable());
            assertAppFont(message, "notify message");
            TextView close = dialog.findViewById(android.R.id.button1);
            assertEquals("Close", close.getText().toString());
            assertAppFont(close, "notify close");
        });
        assertButton48(dialog, android.R.id.button1);
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
    }

    @Test public void notifyOnFinishingHostSwallowsBadToken() throws Exception {
        instrumentation.runOnMainSync(() -> host.finish());
        instrumentation.waitForIdleSync();
        // Must return normally: the BadToken swallow is preserved.
        instrumentation.runOnMainSync(() ->
                Notify_MT.Notify(host, "Late", "too late", "Close"));
    }

    @Test public void alertProgressAndCircularChrome() throws Exception {
        // Construction inflates Material indicators (animator-backed), so
        // it must happen on the main thread like production callsites.
        AlertProgress[] progressHolder = new AlertProgress[1];
        instrumentation.runOnMainSync(() -> progressHolder[0] = new AlertProgress(host));
        AlertProgress progress = progressHolder[0];
        progress.setTitle("Processing");
        progress.setMessage("Working on it");
        progress.setProgress(40);
        instrumentation.runOnMainSync(progress::show);
        View progressDialog = pollTextWindow("Processing", 30_000);
        assertNotNull("AlertProgress shown", progressDialog);
        pollUntil(() -> {
            TextView title = progressDialog.findViewById(
                    io.github.abdurazaaqmohammed.MPManager.R.id.title);
            return title != null && "Processing".contentEquals(title.getText());
        }, "Progress title applied");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(progressDialog.findViewById(
                    io.github.abdurazaaqmohammed.MPManager.R.id.title), "progress title");
            assertAppFont(progressDialog.findViewById(
                    io.github.abdurazaaqmohammed.MPManager.R.id.message), "progress message");
            assertTrue("Progress dialog showing", progress.isShowing());
        });
        instrumentation.runOnMainSync(progress::dismiss);
        pollUntil(() -> !progress.isShowing(), "AlertProgress dismissed");

        AlertCircularProgress[] circularHolder = new AlertCircularProgress[1];
        instrumentation.runOnMainSync(
                () -> circularHolder[0] = new AlertCircularProgress(host));
        AlertCircularProgress circular = circularHolder[0];
        circular.setTitle("Loading");
        circular.setMessage("Please wait");
        circular.show();
        View circularDialog = pollTextWindow("Loading", 30_000);
        assertNotNull("AlertCircularProgress shown", circularDialog);
        pollUntil(() -> {
            TextView title = circularDialog.findViewById(
                    io.github.abdurazaaqmohammed.MPManager.R.id.progress_title);
            return title != null && "Loading".contentEquals(title.getText());
        }, "Circular title applied");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(circularDialog.findViewById(
                    io.github.abdurazaaqmohammed.MPManager.R.id.progress_title), "circular title");
            assertAppFont(circularDialog.findViewById(
                    io.github.abdurazaaqmohammed.MPManager.R.id.progress_message),
                    "circular message");
        });
        circular.dismiss();
        Thread.sleep(500);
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

    private View pollTextWindow(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                for (TextView candidate : all(root, TextView.class)) {
                    if (candidate.getText() != null
                            && candidate.getText().toString().contains(text)) return root;
                }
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
