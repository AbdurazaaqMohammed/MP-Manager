package io.github.abdurazaaqmohammed.ui.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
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
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.apk.translation.TranslationExportDialog;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * TranslationExportDialog feedback routing (Wave E): all three raw
 * `Toast.makeText` sites (invalid output path, cannot-create-directory,
 * exported confirmation) now route through `MpFeedback` helpers. Driven
 * legs: both helper overloads complete on the real dialog instance
 * wired into the launched ArscEditorPlus host, and the real export
 * dialog with an emptied output path shows the localized
 * invalid-path feedback through its migrated site (observed via the
 * accessibility notification channel; this host layout has no bottom
 * bar, so presentation is the unanchored Toast/Snackbar fallback).
 * The cannot-create and exported legs need a failing mkdir / a real
 * exportable APK and are not driven here.
 */
@SdkSuppress(minSdkVersion = 29)
public class TranslationExportFeedbackInstrumentedTest {

    private static final String MARKER = "probe-translation-export-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences hints;
    private Map<String, ?> hintsBefore;
    private File probe;
    private ArscEditorPlusActivity host;
    private TranslationExportDialog exportDialog;
    private final ConcurrentLinkedQueue<String> toastTexts = new ConcurrentLinkedQueue<>();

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
        instrumentation.runOnMainSync(AppFont::invalidate);
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
        // A real resources.arsc (extracted from the test APK) so the editor
        // load succeeds and the activity stays alive for the legs.
        probe = File.createTempFile("translation-feedback-", ".arsc", context.getFilesDir());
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
        pollUntil(() -> {
            exportDialog = readExportDialog();
            return exportDialog != null;
        }, "Export dialog constructed");
        pollUntil(() -> host.data != null && !host.data.stringEntries("").isEmpty(),
                "ARSC model loaded before export checks");
    }

    @Test public void previewCountLabelUsesOnSurfaceVariantToken() throws Exception {
        instrumentation.runOnMainSync(() -> {
            View preview = LayoutInflater.from(host).inflate(
                    R.layout.dialog_translation_preview, null);
            TextView count = preview.findViewById(R.id.translation_count);
            assertNotNull("Preview count present", count);
            assertEquals("Preview count uses colorOnSurfaceVariant token",
                    MaterialColors.getColor(host,
                            com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                    count.getCurrentTextColor());
        });
    }

    @After public void tearDown() {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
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

    @Test public void feedbackHelpersComplete() throws Exception {
        Method byText = TranslationExportDialog.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = TranslationExportDialog.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(exportDialog, MARKER);
                byRes.invoke(exportDialog, R.string.invalid_file_path);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void emptyOutputPathLegShowsFeedback() throws Exception {
        toastTexts.clear();
        Method show = TranslationExportDialog.class.getDeclaredMethod("show", File.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(exportDialog, new File(context.getCacheDir(), "probe.apk"));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String title = context.getString(R.string.export_strings);
        View dialogRoot = pollWindows(() -> findWindowWithText(title), "Export dialog shown");
        EditText outputPath = dialogRoot.findViewById(R.id.translation_output_path);
        assertNotNull("Output path field present", outputPath);
        instrumentation.runOnMainSync(() -> outputPath.setText(""));
        View positive = dialogRoot.findViewById(android.R.id.button1);
        assertNotNull("Export button present", positive);
        instrumentation.runOnMainSync(positive::performClick);
        assertFeedbackShown(context.getString(R.string.invalid_file_path));
    }

    private TranslationExportDialog readExportDialog() {
        try {
            Field field = ArscEditorPlusActivity.class.getDeclaredField("translationExportDialog");
            field.setAccessible(true);
            return (TranslationExportDialog) field.get(host);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void assertFeedbackShown(String expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 4_000;
        boolean[] seen = {false};
        while (SystemClock.uptimeMillis() < deadline && !seen[0]) {
            seen[0] = toastTexts.contains(expected) || snackbarShown(expected);
            if (!seen[0]) Thread.sleep(200);
        }
        assertTrue("Feedback shown via MpFeedback: " + expected + "; observed=" + toastTexts, seen[0]);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private boolean snackbarShown(String expected) {
        boolean[] found = {false};
        instrumentation.runOnMainSync(() -> {
            View decor = host.getWindow().getDecorView();
            for (TextView text : all(decor, TextView.class)) {
                if (text.getText() != null && expected.contentEquals(text.getText())) {
                    found[0] = true;
                    return;
                }
            }
        });
        return found[0];
    }

    private View pollWindows(java.util.function.Supplier<View> finder, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        View found = finder.get();
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(200);
            found = finder.get();
        }
        assertNotNull(what, found);
        return found;
    }

    private View findWindowWithText(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root == host.getWindow().peekDecorView()) continue;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    return root;
                }
            }
        }
        return null;
    }

    private TextView findTextInHost(String text) {
        for (TextView candidate : all(host.getWindow().getDecorView(), TextView.class)) {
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
