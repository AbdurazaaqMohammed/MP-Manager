package io.github.abdurazaaqmohammed.feature.apk;
import io.github.abdurazaaqmohammed.ui.apk.ApkInfoDialogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import com.google.android.material.color.MaterialColors;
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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;

/**
 * ApkInfoDialogs dialog cluster migration (Wave C): all four raw
 * `MaterialAlertDialogBuilder` sites (plugin share confirm with its
 * staged-file cleanup contracts, decompile options, framework
 * download prompt, framework download failure) now build via
 * `BaseDialog.builder` with `DialogUtil.showHorizontal` / create +
 * keepButtonsHorizontal and the file's existing shared app-font
 * chrome helpers. Driven legs on the real MainActivity host: the
 * decompile-options dialog shows and cancels, and its Decompile
 * action routes into the migrated framework-download prompt (fresh
 * regression install has no cached framework) which cancels without
 * downloading. The plugin-share confirm needs a staged plugin share
 * fixture and the download-failure dialog needs a failing framework
 * download; both share the migrated construction.
 */
@SdkSuppress(minSdkVersion = 29)
public class ApkInfoDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private ApkInfoDialogs dialogs;
    private File probeApk;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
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
        dialogs = new ApkInfoDialogs(host, null, new UIHelper(host), true, null, null, null);
        probeApk = new File(context.getCacheDir(), "probe.apk");
        Files.write(probeApk.toPath(), "probe".getBytes(StandardCharsets.UTF_8));
    }

    @After public void tearDown() throws Exception {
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
        if (probeApk != null) probeApk.delete();
    }

    @Test public void switchTitleUsesOnSurfaceToken() throws Exception {
        instrumentation.runOnMainSync(() -> {
            View row = LayoutInflater.from(host).inflate(R.layout.item_switch, null);
            TextView title = row.findViewById(R.id.title);
            assertNotNull("Switch title present", title);
            assertEquals("Switch title uses colorOnSurface token",
                    MaterialColors.getColor(host,
                            com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                    title.getCurrentTextColor());
        });
    }

    @Test public void decompileOptionsShowsAndCancels() throws Exception {
        instrumentation.runOnMainSync(() ->
                dialogs.showDecompileOptionsDialog(probeApk, "probe.apk"));
        View dialog = pollByTitle(context.getString(R.string.decompile_options), 15_000);
        assertNotNull("Decompile options shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void frameworkPromptShowsFromDecompileAndCancels() throws Exception {
        prefs.edit().putInt("fwVer", 35).putInt("decodeTypes", 0)
                .remove("decompile_aapt2").remove("decompile_engine").commit();
        File framework = new File(context.getFilesDir(), "frameworks/android_35.apk");
        File parked = new File(framework.getParentFile(), "android_35.apk.test-" + System.nanoTime());
        boolean cached = framework.isFile();
        if (cached) assertTrue("Park the cached framework", framework.renameTo(parked));
        try {
            instrumentation.runOnMainSync(() ->
                    dialogs.showDecompileOptionsDialog(probeApk, "probe.apk"));
            View dialog = pollByTitle(context.getString(R.string.decompile_options), 15_000);
            assertNotNull("Decompile options shown", dialog);
            View decompile = dialog.findViewById(android.R.id.button1);
            assertNotNull("Decompile button present", decompile);
            instrumentation.runOnMainSync(decompile::performClick);
            View prompt = pollByTitle(context.getString(R.string.framework_download_title), 15_000);
            assertNotNull("Framework download prompt shown", prompt);
            View cancel = prompt.findViewById(android.R.id.button2);
            assertNotNull("Prompt cancel present", cancel);
            instrumentation.runOnMainSync(cancel::performClick);
            awaitDetached(prompt);
            assertTrue("Activity still alive", !host.isDestroyed());
        } finally {
            if (cached) assertTrue("Restore the cached framework", parked.renameTo(framework));
        }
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
