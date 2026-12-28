package io.github.abdurazaaqmohammed.feature.crypto;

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
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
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
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.files.crypto.FileCryptoActivity;
import io.github.abdurazaaqmohammed.ui.files.crypto.FileCryptoActivity;

/**
 * FileCryptoActivity dialog cluster migration (Wave A): all six raw
 * `MaterialAlertDialogBuilder` sites (installed-app picker, decode
 * failure note, batch results, preview viewer, extract result,
 * AI-analysis report) now build via `BaseDialog.builder` with
 * builder-context widget construction, `DialogUtil.showHorizontal` /
 * create + keepButtonsHorizontal, and shared app-font chrome (the
 * preview meta label is applied explicitly; monospace preview body
 * preserved). Driven legs on the real launched screen: the
 * installed-app picker shows and cancels, the preview viewer shows
 * over text bytes and closes, and the AI-analysis report dialog
 * shows for a constructed finding and dismisses via OK. The
 * decode/batch/extract outcome dialogs share the migrated
 * message-dialog construction and need a full decrypt flow to reach.
 * The typed inputs, scanned workspace (source/findings/selection),
 * status/detail texts and both scroll positions also survive plain
 * recreation via the saved-state bundle, beyond the minimize-parked
 * path.
 */
@SdkSuppress(minSdkVersion = 29)
public class FileCryptoDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private FileCryptoActivity host;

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
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (FileCryptoActivity) instrumentation.startActivitySync(
                new Intent(context, FileCryptoActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> first(host.getWindow().getDecorView(), MaterialToolbar.class) != null,
                "Toolbar present");
    }

    @After public void tearDown() {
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
    }

    @Test public void workspaceInputsAndScrollsRestoredAcrossRecreation() throws Exception {
        File fixture = new File(context.getCacheDir(), "probe-source.bin");
        java.nio.file.Files.write(fixture.toPath(), new byte[64]);
        List<io.github.abdurazaaqmohammed.domain.crypto.CryptoFinding> fabricated = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            fabricated.add(makeFinding("probe" + i, "/probe/file" + i, "ZIP", "probe-status", 2048L * (i + 1)));
        }
        Method applyRestored = FileCryptoActivity.class.getDeclaredMethod(
                "applyRestoredWorkspace", File.class, String.class, List.class,
                io.github.abdurazaaqmohammed.domain.crypto.CryptoFinding.class, CharSequence.class, CharSequence.class);
        applyRestored.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                applyRestored.invoke(host, fixture, "", fabricated, fabricated.get(25),
                        "probe-status-text", "probe-detail-text");
                ((EditText) fieldOf(host, "passwordInput")).setText("probe-password");
                ((EditText) fieldOf(host, "keyInput")).setText("probe-key");
                ((EditText) fieldOf(host, "ivInput")).setText("probe-iv");
                ((EditText) fieldOf(host, "outputInput")).setText("/probe/output");
                ((ListView) fieldOf(host, "list")).setSelection(25);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
        pollUntil(() -> {
            try {
                ListView list = fieldOf(host, "list");
                ScrollView page = fieldOf(host, "pageScroll");
                return list.getHeight() > 0 && page.getHeight() > 0
                        && list.getFirstVisiblePosition() > 0;
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }, "Findings list scrolled to selection");
        instrumentation.runOnMainSync(() -> {
            try {
                ScrollView page = fieldOf(host, "pageScroll");
                page.scrollBy(0, page.getHeight() / 3);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        int[] before = {-1, -1};
        pollUntil(() -> {
            try {
                ListView list = fieldOf(host, "list");
                ScrollView page = fieldOf(host, "pageScroll");
                before[0] = list.getFirstVisiblePosition();
                before[1] = page.getScrollY();
                return before[0] > 0 && before[1] > 0;
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }, "Both scrolls moved");
        final int expectedListPos = before[0];
        final int expectedPageScrollY = before[1];

        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                FileCryptoActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            FileCryptoActivity restored = (FileCryptoActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("File crypto recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();

        int[] diag = {-1, -1, -1};
        boolean[] restoredOk = {false};
        String[] diagText = {null};
        long deadline = SystemClock.uptimeMillis() + 20_000;
        while (SystemClock.uptimeMillis() < deadline && !restoredOk[0]) {
            instrumentation.runOnMainSync(() -> {
                try {
                    ListView list = fieldOf(host, "list");
                    ScrollView page = fieldOf(host, "pageScroll");
                    diag[0] = list.getFirstVisiblePosition();
                    diag[1] = page.getScrollY();
                    ArrayAdapter<?> adapter = fieldOf(host, "adapter");
                    diag[2] = adapter.getCount();
                    Object selected = fieldOf(host, "selected");
                    String selectedName = selected instanceof io.github.abdurazaaqmohammed.domain.crypto.CryptoFinding f
                            ? f.name() : null;
                    diagText[0] = "probe-password".equals(
                            ((EditText) fieldOf(host, "passwordInput")).getText().toString())
                            && "probe-key".equals(
                            ((EditText) fieldOf(host, "keyInput")).getText().toString())
                            && "probe-iv".equals(
                            ((EditText) fieldOf(host, "ivInput")).getText().toString())
                            && "/probe/output".equals(
                            ((EditText) fieldOf(host, "outputInput")).getText().toString())
                            && "probe-status-text".equals(
                            ((TextView) fieldOf(host, "statusText")).getText().toString())
                            && "probe-detail-text".equals(
                            ((TextView) fieldOf(host, "detailText")).getText().toString())
                            && ((TextView) fieldOf(host, "sourceInfo")).getText() != null
                            && ((TextView) fieldOf(host, "sourceInfo")).getText().toString()
                            .contains("probe-source.bin")
                            ? "inputs+texts-ok" : "inputs+texts-mismatch";
                    restoredOk[0] = diag[0] == expectedListPos && diag[2] == 40
                            && Math.abs(diag[1] - expectedPageScrollY) <= 2
                            && "probe25".equals(selectedName)
                            && "inputs+texts-ok".equals(diagText[0]);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            if (!restoredOk[0]) Thread.sleep(200);
        }
        assertTrue("Workspace restored (listPos=" + diag[0] + " expected=" + expectedListPos
                + " pageScrollY=" + diag[1] + " expected=" + expectedPageScrollY
                + " count=" + diag[2] + " " + diagText[0] + ")", restoredOk[0]);
    }

    @SuppressWarnings("unchecked")
    private static <T> T fieldOf(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    @Test public void pickInstalledAppShowsAndCancels() throws Exception {
        Method pick = FileCryptoActivity.class.getDeclaredMethod("pickInstalledApp");
        pick.setAccessible(true);
        instrumentation.runOnMainSync(() -> invoke(pick));
        View dialog = pollByTitle(context.getString(R.string.crypto_pick_app_title), 15_000);
        assertNotNull("Pick-app dialog shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void previewDialogShowsAndCloses() throws Exception {
        Method show = FileCryptoActivity.class.getDeclaredMethod(
                "showPreview", String.class, byte[].class);
        show.setAccessible(true);
        byte[] data = "probe preview body".getBytes(StandardCharsets.UTF_8);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host, "Probe Preview", data);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle("Probe Preview", 15_000);
        assertNotNull("Preview dialog shown", dialog);
        View close = dialog.findViewById(android.R.id.button1);
        assertNotNull("Close button present", close);
        assertNotNull("Copy-text button present", dialog.findViewById(android.R.id.button3));
        instrumentation.runOnMainSync(close::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void askAiReportShowsAndOkDismisses() throws Exception {
        io.github.abdurazaaqmohammed.domain.crypto.CryptoFinding finding =
                makeFinding("probe.bin", "/probe/probe.bin", "ProbeType", "ProbeStatus", 0L);
        Field selected = FileCryptoActivity.class.getDeclaredField("selected");
        selected.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                selected.set(host, finding);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Method askAi = FileCryptoActivity.class.getDeclaredMethod("askAi");
        askAi.setAccessible(true);
        instrumentation.runOnMainSync(() -> invoke(askAi));
        View dialog = pollByTitle(
                context.getString(R.string.crypto_analysis_dialog_title), 15_000);
        assertNotNull("AI report dialog shown", dialog);
        View ok = dialog.findViewById(android.R.id.button2);
        assertNotNull("OK button present", ok);
        instrumentation.runOnMainSync(ok::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private void invoke(Method method) {
        try {
            method.invoke(host);
        } catch (Exception e) {
            throw new RuntimeException(e);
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

    private static <T extends View> T first(View root, Class<T> type) {
        if (root == null) return null;
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = first(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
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

    private static io.github.abdurazaaqmohammed.domain.crypto.CryptoFinding makeFinding(
            String name, String path, String type, String status, long size) throws Exception {
        Class<?> cls = Class.forName("io.github.abdurazaaqmohammed.ui.files.crypto.FileCryptoActivity$SavedFinding");
        java.lang.reflect.Constructor<?> c = cls.getDeclaredConstructor(android.os.Bundle.class);
        c.setAccessible(true);
        android.os.Bundle b = new android.os.Bundle();
        b.putString("name", name);
        b.putString("path", path);
        b.putString("type", type);
        b.putString("status", status);
        b.putLong("size", size);
        return (io.github.abdurazaaqmohammed.domain.crypto.CryptoFinding) c.newInstance(b);
    }

}
