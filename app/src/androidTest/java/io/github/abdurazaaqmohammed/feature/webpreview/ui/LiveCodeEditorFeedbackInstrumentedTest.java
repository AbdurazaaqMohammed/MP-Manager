package io.github.abdurazaaqmohammed.feature.webpreview.ui;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.LiveCodeEditor;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.LiveCodingWorkspace;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * LiveCodeEditor feedback routing (Wave F): the single raw
 * `Toast.makeText` site (editor info-button notice) now routes through
 * an `MpFeedback` helper that unwraps the root context to the hosting
 * activity. The LiveReload layout has no bottom bar, so presentation
 * falls back to Toast; legs assert the observable contracts — the
 * helper completing on the real editor instance wired into the
 * launched workspace, and the real info-button click completing
 * through its migrated site. The overflow menu now shows via
 * `PopupMenus` (its Undo item routed through the migrated popup).
 */
@SdkSuppress(minSdkVersion = 29)
public class LiveCodeEditorFeedbackInstrumentedTest {

    private static final String MARKER = "probe-live-code-editor-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File libraryFile;
    private byte[] libraryBefore;
    private LiveReloadActivity host;
    private LiveCodeEditor codeEditor;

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
            codeEditor = readCodeEditor();
            return codeEditor != null && host.findViewById(R.id.lr_toolbar) != null;
        }, "Workspace constructed with toolbar");
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
        codeEditor = null;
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

    @Test public void feedbackHelperCompletes() throws Exception {
        Method feedback = LiveCodeEditor.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(codeEditor, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void infoButtonLegCompletes() throws Exception {
        pollUntil(() -> {
            View info = host.findViewById(R.id.lr_editor_info_btn);
            return info != null && info.isShown();
        }, "Info button shown");
        View info = host.findViewById(R.id.lr_editor_info_btn);
        instrumentation.runOnMainSync(info::performClick);
        Thread.sleep(400);
        assertTrue("Activity still alive after info feedback", !host.isDestroyed());
    }

    @Test public void overflowMenuPopupRoutesUndo() throws Exception {
        Method show = LiveCodeEditor.class.getDeclaredMethod("showOverflowMenu", View.class);
        show.setAccessible(true);
        View anchor = host.findViewById(R.id.lr_toolbar);
        assertNotNull("Toolbar anchor present", anchor);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(codeEditor, anchor);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String saveFile = context.getString(R.string.wp_lc_save_file);
        View popup = pollWindows(() -> findPopupRoot(saveFile), "Overflow popup shown");
        clickPopupItem(popup, context.getString(R.string.undo));
        awaitDetached(popup);
        assertTrue("Activity still alive after undo routing", !host.isDestroyed());
    }

    private View findPopupRoot(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                    || root == host.getWindow().peekDecorView()) continue;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null
                        && text.contentEquals(candidate.getText())) return root;
            }
        }
        return null;
    }

    private void clickPopupItem(View popup, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            for (TextView candidate : all(popup, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    View row = candidate;
                    while (row.getParent() instanceof View parent
                            && !(parent instanceof android.widget.ListView)) {
                        row = parent;
                    }
                    android.widget.ListView list = (android.widget.ListView) row.getParent();
                    int index = list.indexOfChild(row);
                    assertTrue("Popup item click handled: " + text,
                            list.performItemClick(row, index,
                                    list.getAdapter().getItemId(index)));
                    return;
                }
            }
            throw new AssertionError("Popup item not found: " + text);
        });
        instrumentation.waitForIdleSync();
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

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Popup dismissed");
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

    private LiveCodeEditor readCodeEditor() {
        try {
            Field workspaceField = LiveReloadActivity.class.getDeclaredField("workspace");
            workspaceField.setAccessible(true);
            LiveCodingWorkspace workspace =
                    (LiveCodingWorkspace) workspaceField.get(host);
            if (workspace == null) return null;
            Field editorField = LiveCodingWorkspace.class.getDeclaredField("codeEditor");
            editorField.setAccessible(true);
            return (LiveCodeEditor) editorField.get(workspace);
        } catch (Exception e) {
            throw new RuntimeException(e);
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
