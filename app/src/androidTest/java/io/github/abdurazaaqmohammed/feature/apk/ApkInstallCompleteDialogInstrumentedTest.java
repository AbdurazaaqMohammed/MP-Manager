package io.github.abdurazaaqmohammed.feature.apk;
import io.github.abdurazaaqmohammed.ui.apk.ApkInstallDialogHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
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
import io.github.abdurazaaqmohammed.privilege.internal.PrivilegedInstaller;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * ApkInstallDialogHelper install-complete dialog: the last raw-builder site
 * in the helper, now on `BaseDialog`/`showHorizontal` with shared chrome and
 * `MpFeedback` routing. Driven reflectively (the dialog is the tail of a real
 * PackageInstaller flow) over the app's own parseable APK; the warning leg
 * seeds `PrivilegedInstaller.lastWarning` reflectively and verifies the
 * long-press copy contract.
 */
@SdkSuppress(minSdkVersion = 29)
public class ApkInstallCompleteDialogInstrumentedTest {

    private static final String WARNING = "probe warning text";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;
    private ApkInstallDialogHelper helper;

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
        fontFile = new File(context.getFilesDir(), "install-complete-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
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
        helper = new ApkInstallDialogHelper(host);
    }

    @After public void tearDown() throws Exception {
        setLastWarning("");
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

    @Test public void installCompleteChromeAndOkDismisses() throws Exception {
        View dialog = showInstallComplete();
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "install-complete title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Install-complete message present", message);
            assertAppFont(message, "install-complete message");
            assertTrue("Message names the installed app",
                    message.getText().toString().contains("ProbeApp"));
            assertAppFont(dialog.findViewById(android.R.id.button1), "launch button");
            assertAppFont(dialog.findViewById(android.R.id.button2), "OK button");
        });
        pollUntil(() -> {
            Button launch = dialog.findViewById(android.R.id.button1);
            Button ok = dialog.findViewById(android.R.id.button2);
            return launch != null && ok != null && launch.isLaidOut() && ok.isLaidOut()
                    && launch.getHeight() >= dp48() && ok.getHeight() >= dp48();
        }, "Install-complete buttons at least 48dp");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    @Test public void warningLongPressCopiesWarning() throws Exception {
        setLastWarning(WARNING);
        View dialog = showInstallComplete();
        instrumentation.runOnMainSync(() -> {
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Install-complete message present", message);
            assertNotNull("Warning message is link-movement enabled",
                    message.getMovementMethod());
            assertTrue("Warning message long-click handled", message.performLongClick());
        });
        pollUntil(() -> {
            ClipboardManager cm = (ClipboardManager) context
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return false;
            ClipData clip = cm.getPrimaryClip();
            return clip != null && clip.getItemCount() > 0
                    && clip.getItemAt(0).getText() != null
                    && WARNING.contentEquals(clip.getItemAt(0).getText().toString());
        }, "Warning copied to the clipboard on long-press");
        pollUntil(() -> findTextInHost(context.getString(R.string.copied)) != null,
                "Copied feedback shown");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    private View showInstallComplete() throws Exception {
        Method show = ApkInstallDialogHelper.class.getDeclaredMethod(
                "showInstallCompleteDialog", CharSequence.class, File.class);
        show.setAccessible(true);
        File apk = new File(context.getApplicationInfo().sourceDir);
        assertTrue("Fixture APK exists", apk.isFile());
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(helper, "ProbeApp", apk);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.installation_complete), 30_000);
        assertNotNull("Install-complete dialog shown", dialog);
        return dialog;
    }

    private void setLastWarning(String warning) throws Exception {
        Field field = PrivilegedInstaller.class.getDeclaredField("lastWarning");
        field.setAccessible(true);
        field.set(null, warning);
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

    private int dp48() {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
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
            if (timeoutMs <= 1) return null;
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
            Thread.sleep(150);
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
        throw new AssertionError("Dialog dismissed");
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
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

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity act ? act : null;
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
