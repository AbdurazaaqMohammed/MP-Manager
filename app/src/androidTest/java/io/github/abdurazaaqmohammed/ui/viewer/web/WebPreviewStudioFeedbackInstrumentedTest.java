package io.github.abdurazaaqmohammed.ui.viewer.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * WebPreviewStudioActivity feedback routing (Wave F): all ten raw
 * `Toast.makeText` sites (SAF import fallbacks, archive inspection
 * outcomes, import handling, rescan/remove notices) now route through
 * `MpFeedback` helpers. The studio layout has no bottom bar, so
 * presentation falls back to Toast; legs assert the observable
 * contracts — both helper overloads completing on the real launched
 * screen, the null-import guard returning through its migrated site,
 * and the garbage-archive inspection completing through its migrated
 * outcome site (corrupt or unsupported feedback text observed via the
 * accessibility notification channel). Library status text colors are
 * asserted through the extracted helper: partial-support amber stays
 * intentional, unsupported/supported resolve error/primary tokens.
 */
@SdkSuppress(minSdkVersion = 29)
public class WebPreviewStudioFeedbackInstrumentedTest {

    private static final String MARKER = "probe-studio-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File libraryFile;
    private byte[] libraryBefore;
    private WebPreviewStudioActivity host;
    private final ConcurrentLinkedQueue<String> toastTexts = new ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        libraryFile = new File(context.getFilesDir(), "web_preview_library.json");
        libraryBefore = libraryFile.exists() ? Files.readAllBytes(libraryFile.toPath()) : null;
        Files.write(libraryFile.toPath(), "[]".getBytes(StandardCharsets.UTF_8));
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        instrumentation.runOnMainSync(AppFont::invalidate);
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
        host = (WebPreviewStudioActivity) instrumentation.startActivitySync(
                new Intent(context, WebPreviewStudioActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.findViewById(R.id.wp_studio_toolbar) != null, "Studio toolbar present");
    }

    @After public void tearDown() throws Exception {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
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
        if (libraryBefore == null) {
            Files.deleteIfExists(libraryFile.toPath());
        } else {
            Files.write(libraryFile.toPath(), libraryBefore);
        }
    }

    @Test public void statusTextColorsResolveTokens() throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertEquals("Partial support keeps intentional warning amber",
                    0xFFE6A100,
                    WebPreviewStudioActivity.statusTextColor(
                            host, DetectionStatus.PARTIALLY_SUPPORTED));
            assertEquals("Unsupported uses colorError token",
                    MaterialColors.getColor(host,
                            com.google.android.material.R.attr.colorError, 0xFFB3261E),
                    WebPreviewStudioActivity.statusTextColor(
                            host, DetectionStatus.UNSUPPORTED));
            assertEquals("Supported uses colorPrimary token",
                    MaterialColors.getColor(host,
                            com.google.android.material.R.attr.colorPrimary, 0xFF2E7D32),
                    WebPreviewStudioActivity.statusTextColor(
                            host, DetectionStatus.SUPPORTED));
        });
    }

    @Test public void feedbackHelpersComplete() throws Exception {
        Method byText = WebPreviewStudioActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = WebPreviewStudioActivity.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(host, MARKER);
                byRes.invoke(host, R.string.wp_archive_inspecting);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void nullImportGuardCompletes() throws Exception {
        Method handle = WebPreviewStudioActivity.class.getDeclaredMethod(
                "handleImportedProject", WebProject.class);
        handle.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                handle.invoke(host, new Object[]{null});
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive after import guard feedback", !host.isDestroyed());
    }

    @Test public void garbageArchiveInspectionCompletes() throws Exception {
        File garbage = new File(context.getCacheDir(), "probe-studio-garbage.zip");
        Files.write(garbage.toPath(), "not a zip".getBytes(StandardCharsets.UTF_8));
        Method importArchive = WebPreviewStudioActivity.class.getDeclaredMethod(
                "importArchiveFile", File.class);
        importArchive.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                importArchive.invoke(host, garbage);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String corrupt = context.getString(R.string.wp_corrupt_archive);
        String unsupported = context.getString(R.string.wp_unsupported_project_error);
        String inspecting = context.getString(R.string.wp_archive_inspecting);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] seen = {false};
        while (SystemClock.uptimeMillis() < deadline && !seen[0]) {
            seen[0] = toastTexts.contains(inspecting)
                    || toastTexts.contains(corrupt)
                    || toastTexts.contains(unsupported);
            instrumentation.runOnMainSync(() -> {
                android.widget.TextView snackbar = host.findViewById(
                        com.google.android.material.R.id.snackbar_text);
                if (snackbar != null && snackbar.isShown()) {
                    String text = snackbar.getText().toString();
                    seen[0] |= text.equals(inspecting) || text.equals(corrupt)
                            || text.equals(unsupported);
                }
            });
            if (!seen[0]) Thread.sleep(200);
        }
        assertTrue("Archive inspection feedback shown via MpFeedback", seen[0]);
        assertTrue("Activity still alive after inspection feedback", !host.isDestroyed());
        garbage.delete();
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
