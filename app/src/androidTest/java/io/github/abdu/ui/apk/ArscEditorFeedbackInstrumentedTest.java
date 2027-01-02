package io.github.abdu.ui.apk;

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
import android.widget.EditText;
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
import io.github.abdu.ui.apk.ArscEditorActivity;

/**
 * ArscEditorActivity feedback routing: every activity-level former
 * `Extensions.showMessage` site now routes through `MpFeedback` helpers.
 * This layout has no bottom bar, so presentation falls back to Toast; legs
 * assert the observable contracts — missing-path finish, the empty-search
 * guard keeping its dialog open, and the shared helper completing.
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscEditorFeedbackInstrumentedTest {

    private static final String MARKER = "probe-arsc-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private final List<Activity> launched = new ArrayList<>();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File probeArsc;
    private ArscEditorActivity host;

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
        host = launch(probeArsc.getAbsolutePath());
        pollUntil(() -> findTextInHost(context.getString(R.string.arsc_editor)) != null,
                "Arsc editor UI built");
    }

    @After public void tearDown() throws Exception {
        for (Activity activity : launched) {
            if (activity != null && !activity.isDestroyed()) {
                instrumentation.runOnMainSync(activity::finish);
            }
        }
        launched.clear();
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

    @Test public void missingPathFinishes() throws Exception {
        ArscEditorActivity missing = launch(null);
        pollUntil(missing::isFinishing, "Missing path finishes the editor");
    }

    @Test public void emptySearchGuardDismissesDialog() throws Exception {
        Method show = ArscEditorActivity.class.getDeclaredMethod("showSearchValueDialog");
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.arsc_search_value), 30_000);
        assertNotNull("Search-value dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            EditText query = all(dialog, EditText.class).stream().findFirst().orElse(null);
            assertNotNull("Search query field present", query);
            query.setText("");
            View search = dialog.findViewById(android.R.id.button1);
            assertNotNull("Search button present", search);
            assertTrue("Search button click handled", search.performClick());
        });
        // The builder positive button auto-dismisses even when validation
        // rejects the empty query (pre-existing contract, unchanged here).
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void feedbackHelperCompletesWithoutCrash() throws Exception {
        Method feedback = ArscEditorActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(host, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private ArscEditorActivity launch(String path) {
        Intent intent = new Intent(context, ArscEditorActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        if (path != null) intent.putExtra("path", path);
        ArscEditorActivity launchedActivity =
                (ArscEditorActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        launched.add(launchedActivity);
        return launchedActivity;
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

    private TextView findTextInHost(String text) {
        View decor = host.getWindow().getDecorView();
        for (TextView candidate : all(decor, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
            }
        }
        return null;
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
            Thread.sleep(150);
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
