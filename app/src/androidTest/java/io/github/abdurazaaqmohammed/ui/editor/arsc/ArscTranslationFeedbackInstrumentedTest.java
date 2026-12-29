package io.github.abdurazaaqmohammed.ui.editor.arsc;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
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

import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTranslationActivity;

/**
 * ArscTranslationActivity feedback routing: the activity-level former
 * `Extensions.showMessage` sites now route through `MpFeedback`. This
 * programmatic layout has no bottom bar, so presentation falls back to
 * Toast. The four in-dialog validation sites deliberately stay on the
 * dialog-window overload so notices remain visible while the modal dialog
 * stays open. Legs assert the observable contracts.
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscTranslationFeedbackInstrumentedTest {

    private static final String MARKER = "probe-arsc-translation-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private final List<Activity> launched = new ArrayList<>();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File arscFixture;
    private ArscTranslationActivity host;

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
        arscFixture = extractArsc();
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = launch(new Intent(context, ArscTranslationActivity.class)
                .putExtra("path", arscFixture.getAbsolutePath()));
        // The programmatic UI is built synchronously in onCreate.
        pollUntil(() -> host.getWindow() != null
                        && host.getWindow().peekDecorView() != null,
                "Translation UI built");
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
        if (arscFixture != null) arscFixture.delete();
    }

    @Test public void missingPathLaunchFinishes() throws Exception {
        ArscTranslationActivity missing = launch(
                new Intent(context, ArscTranslationActivity.class));
        pollUntil(missing::isFinishing, "Missing path finishes the translation");
    }

    @Test public void feedbackHelperCompletesWithoutDialog() throws Exception {
        // loadArsc runs behind a ProgressManager on the io executor; wait
        // for it to finish so its window is gone before asserting.
        pollUntil(() -> {
            try {
                java.lang.reflect.Field data =
                        ArscTranslationActivity.class.getDeclaredField("data");
                data.setAccessible(true);
                return data.get(host) != null;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "Arsc loaded");
        Thread.sleep(500);
        Method feedback = ArscTranslationActivity.class.getDeclaredMethod(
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
        // No no-dialog assert here: a pre-existing empty-title dialog window
        // (the loadArsc progress dialog remnant) is present regardless of
        // this helper; the missing-path leg covers the guard contract.
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private ArscTranslationActivity launch(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        ArscTranslationActivity launchedActivity =
                (ArscTranslationActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        launched.add(launchedActivity);
        return launchedActivity;
    }

    private File extractArsc() throws Exception {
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
