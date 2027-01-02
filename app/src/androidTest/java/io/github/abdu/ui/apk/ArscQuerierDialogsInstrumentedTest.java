package io.github.abdu.ui.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ImageButton;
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
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.apk.ArscEditorPlusActivity;

/**
 * ArscQuerier dialog migration (Wave E): both raw
 * `MaterialAlertDialogBuilder` sites (the custom-title querier dialog
 * with its on-show Query/Search-string button overrides, and the
 * settings/help dialog) now build via `BaseDialog.builder` with
 * builder-context widget construction, create + keepButtonsHorizontal
 * (querier) / `DialogUtil.showStyled` (settings), and shared
 * app-font chrome (custom title and help labels applied explicitly,
 * bold preserved). Driven legs on the real loaded editor: the
 * querier dialog shows and Close dismisses; the title-row settings
 * button opens the migrated settings dialog and OK dismisses it,
 * then Close dismisses the querier dialog. The programmatic float,
 * settings and power buttons carry content descriptions.
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscQuerierDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File probeArsc;
    private ArscEditorPlusActivity host;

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
        probeArsc = extractRealArsc();
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (ArscEditorPlusActivity) instrumentation.startActivitySync(
                new Intent(context, ArscEditorPlusActivity.class)
                        .putExtra("path", probeArsc.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost(context.getString(R.string.arsc_editor_plus)) != null,
                "Arsc editor plus UI built");
        pollUntil(() -> host.data != null && !host.data.stringEntries("").isEmpty(),
                "Arsc data loaded");
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
        }
        instrumentation.waitForIdleSync();
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (probeArsc != null) probeArsc.delete();
    }

    @Test public void querierDialogShowsAndCloseDismisses() throws Exception {
        instrumentation.runOnMainSync(() -> ArscQuerier.showDialog(host));
        View dialog = pollWindowWithText(context.getString(R.string.querier_title), 15_000);
        assertNotNull("Querier dialog shown", dialog);
        assertNotNull("Settings button labeled",
                findByContentDescription(dialog, context.getString(R.string.settings)));
        assertNotNull("Power button labeled",
                findByContentDescription(dialog, context.getString(R.string.disable)));
        assertNotNull("Query button present", dialog.findViewById(android.R.id.button1));
        View close = dialog.findViewById(android.R.id.button2);
        assertNotNull("Close button present", close);
        instrumentation.runOnMainSync(close::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void settingsDialogOpensFromTitleAndOkDismisses() throws Exception {
        instrumentation.runOnMainSync(() -> ArscQuerier.showDialog(host));
        View dialog = pollWindowWithText(context.getString(R.string.querier_title), 15_000);
        assertNotNull("Querier dialog shown", dialog);
        ImageButton settings = all(dialog, ImageButton.class).stream().findFirst().orElse(null);
        assertNotNull("Settings button present", settings);
        instrumentation.runOnMainSync(settings::performClick);
        View settingsDialog = pollWindowWithText(
                context.getString(R.string.querier_help_title), 15_000);
        assertNotNull("Settings dialog shown", settingsDialog);
        View ok = settingsDialog.findViewById(android.R.id.button1);
        assertNotNull("Settings OK button present", ok);
        instrumentation.runOnMainSync(ok::performClick);
        awaitDetached(settingsDialog);
        View close = dialog.findViewById(android.R.id.button2);
        assertNotNull("Querier Close still present", close);
        instrumentation.runOnMainSync(close::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void floatButtonIsLabeled() throws Exception {
        String label = context.getString(R.string.resource_querier);
        try {
            instrumentation.runOnMainSync(() -> ArscQuerier.toggleFloat(host));
            instrumentation.waitForIdleSync();
            pollUntil(() -> findByContentDescription(
                            host.getWindow().getDecorView(), label) != null,
                    "Float querier button shown labeled");
            View button = findByContentDescription(
                    host.getWindow().getDecorView(), label);
            assertNotNull("Float button present", button);
            assertEquals("Float button labeled", label,
                    String.valueOf(button.getContentDescription()));
            assertTrue("Activity still alive", !host.isDestroyed());
        } finally {
            instrumentation.runOnMainSync(() -> ArscQuerier.hideFloat(host));
            instrumentation.waitForIdleSync();
        }
    }

    private View findByContentDescription(View root, String description) {
        for (ImageButton candidate : all(root, ImageButton.class)) {
            if (candidate.getContentDescription() != null
                    && description.contentEquals(candidate.getContentDescription())) {
                return candidate;
            }
        }
        return null;
    }

    private View pollWindowWithText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                for (TextView candidate : all(root, TextView.class)) {
                    if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                        return root;
                    }
                }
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

    private File extractRealArsc() throws Exception {
        File out = new File(context.getCacheDir(), "probe-resources.arsc");
        try (ZipFile zip = new ZipFile(new File(context.getApplicationInfo().sourceDir))) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if ("resources.arsc".equals(entry.getName())) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, out.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    return out;
                }
            }
        }
        throw new AssertionError("resources.arsc not found in the test APK");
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
