package io.github.abdurazaaqmohammed.feature.webpreview.ui;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.LiveCodingWorkspace;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.ProjectFileExplorer;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * ProjectFileExplorer feedback routing (Wave F): all three raw
 * `Toast.makeText` sites (read-only new-file guard, invalid new-file
 * name, copied relative path) now route through `MpFeedback` helpers.
 * The LiveReload layout has no bottom bar, so presentation falls back
 * to Toast; legs assert the observable contracts — both helper
 * overloads completing on the real explorer instance wired into the
 * launched workspace, and the real new-file prompt entry completing
 * through its migrated guard/dialog path. The invalid-name and
 * copy-path legs are dialog-driven and not driven here.
 */
@SdkSuppress(minSdkVersion = 29)
public class ProjectFileExplorerFeedbackInstrumentedTest {

    private static final String MARKER = "probe-explorer-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File libraryFile;
    private byte[] libraryBefore;
    private LiveReloadActivity host;
    private ProjectFileExplorer explorer;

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
        host = (LiveReloadActivity) instrumentation.startActivitySync(
                new Intent(context, LiveReloadActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> {
            explorer = readExplorer();
            return explorer != null && host.findViewById(R.id.lr_toolbar) != null;
        }, "Explorer wired with toolbar");
    }

    @After public void tearDown() throws Exception {
        dismissDialogs();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
        explorer = null;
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

    @Test public void feedbackHelpersComplete() throws Exception {
        Method byText = ProjectFileExplorer.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = ProjectFileExplorer.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(explorer, MARKER);
                byRes.invoke(explorer, R.string.wp_lc_readonly_notice);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void promptNewFileEntryCompletes() throws Exception {
        Method prompt = ProjectFileExplorer.class.getDeclaredMethod("promptNewFileDialog");
        prompt.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                prompt.invoke(explorer);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(600);
        assertTrue("Activity still alive after prompt entry", !host.isDestroyed());
        dismissDialogs();
    }

    private ProjectFileExplorer readExplorer() {
        try {
            Field workspaceField = LiveReloadActivity.class.getDeclaredField("workspace");
            workspaceField.setAccessible(true);
            LiveCodingWorkspace workspace =
                    (LiveCodingWorkspace) workspaceField.get(host);
            if (workspace == null) return null;
            Field explorerField = LiveCodingWorkspace.class.getDeclaredField("fileExplorer");
            explorerField.setAccessible(true);
            return (ProjectFileExplorer) explorerField.get(workspace);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void dismissDialogs() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 2_000;
        while (SystemClock.uptimeMillis() < deadline) {
            View cancel = null;
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == host.getWindow().peekDecorView()) continue;
                cancel = root.findViewById(android.R.id.button2);
                if (cancel != null) break;
            }
            if (cancel != null) {
                View button = cancel;
                instrumentation.runOnMainSync(button::performClick);
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(150);
        }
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
