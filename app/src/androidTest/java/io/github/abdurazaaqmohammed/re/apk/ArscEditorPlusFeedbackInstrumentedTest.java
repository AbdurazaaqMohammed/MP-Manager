package io.github.abdurazaaqmohammed.re.apk;

import static org.junit.Assert.assertFalse;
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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * ArscEditorPlusActivity feedback routing: every activity-level former
 * `Extensions.showMessage` site now routes through `MpFeedback` helpers.
 * The three in-dialog validation sites keep the dialog-window
 * `Extensions` overload (their dialogs stay open on failure, so an
 * activity-window Snackbar would be hidden behind the modal — the
 * established TranslationMode precedent). Driven through the shared helper
 * and the real double-press-exit contract.
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscEditorPlusFeedbackInstrumentedTest {

    private static final String MARKER = "probe-arsc-feedback-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private ArscEditorPlusActivity host;
    private File probe;
    private final java.util.List<String> toastTexts = new java.util.concurrent.CopyOnWriteArrayList<>();
    private SharedPreferences hints;
    private Map<String, ?> hintsBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        hints = context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        hintsBefore = new HashMap<>(hints.getAll());
        assertTrue(hints.edit().putBoolean(EditorLongPressHints.prefKey("arsc_editor_plus"), true).commit());
        // Non-root startup so the activity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == android.view.accessibility.AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
        instrumentation.runOnMainSync(AppFont::invalidate);
        // A real resources.arsc (extracted from the test APK) so the editor
        // load succeeds and the activity stays alive for the legs.
        probe = File.createTempFile("feedback-resources-", ".arsc", context.getFilesDir());
        boolean extracted = false;
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(
                new File(context.getApplicationInfo().sourceDir))) {
            java.util.zip.ZipEntry entry = zip.getEntry("resources.arsc");
            if (entry != null) {
                try (InputStream in = zip.getInputStream(entry)) {
                    java.nio.file.Files.copy(in, probe.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    extracted = true;
                }
            }
        }
        assertTrue("resources.arsc extracted from the test APK", extracted);
        host = (ArscEditorPlusActivity) instrumentation.startActivitySync(
                new Intent(context, ArscEditorPlusActivity.class)
                        .putExtra("path", probe.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost(context.getString(R.string.arsc_editor_plus)) != null,
                "Arsc editor UI built");
        pollUntil(() -> host.data != null && !host.data.stringEntries("").isEmpty(),
                "ARSC model loaded before feedback checks");
    }

    @After public void tearDown() throws Exception {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (probe != null) {
            new File(probe.getPath() + ".bak").delete();
            probe.delete();
        }
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                restore(hints, hintsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
    }

    @Test public void feedbackHelperCompletesWithoutDialog() throws Exception {
        Method feedback = ArscEditorPlusActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(host, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(() -> toastTexts.contains(MARKER) || findTextInHost(MARKER) != null, "Feedback marker appears");
        instrumentation.runOnMainSync(() ->
                assertFalse("Feedback helper shows no dialog", hasDialogWindow()));
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void doublePressExitContract() throws Exception {
        Method prompt = ArscEditorPlusActivity.class.getDeclaredMethod("promptDoublePressExit");
        prompt.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                prompt.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertFalse("First press only arms the exit", host.isFinishing());

        instrumentation.runOnMainSync(() -> {
            try {
                prompt.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(host::isFinishing, "Second press within the window finishes");
    }

    private boolean hasDialogWindow() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown()
                    || root == host.getWindow().peekDecorView()) continue;
            if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null) return true;
        }
        return false;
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
