package io.github.abdurazaaqmohammed.ui.system;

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
import android.widget.Button;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.system.ProcessMonitorActivity;

/**
 * ProcessMonitorActivity dialog tail: force-stop confirmation dialogs on
 * `BaseDialog`/`showHorizontal` with shared chrome and `MpFeedback` routing
 * for the self-stop / stopped / app-info-unavailable messages. Driven
 * reflectively with fabricated entries; the destructive force-stop positive
 * action is never confirmed. An unsaved search draft and the list
 * scroll position survive recreation via the saved-state bundle.
 */
@SdkSuppress(minSdkVersion = 29)
public class ProcessMonitorDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private ProcessMonitorActivity host;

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
        fontFile = new File(context.getFilesDir(), "process-monitor-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (ProcessMonitorActivity) instrumentation.startActivitySync(
                new Intent(context, ProcessMonitorActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost(context.getString(R.string.process_monitor_title)) != null,
                "Process monitor UI built");
    }

    @After public void tearDown() throws Exception {
        setCachedBackend(io.github.abdurazaaqmohammed.domain.tools.process.PrivilegeMode.NONE);
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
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
        if (fontFile != null) fontFile.delete();
    }

    @Test public void searchDraftRestoredAcrossRecreation() throws Exception {
        instrumentation.runOnMainSync(() -> {
            EditText search = all(host.getWindow().getDecorView(), EditText.class)
                    .stream().findFirst().orElseThrow();
            search.setText("probe-query");
        });
        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                ProcessMonitorActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            ProcessMonitorActivity restored = (ProcessMonitorActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Process monitor recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost("probe-query") != null, "Search draft restored");
    }

    @Test public void selfStopShowsNoDialog() throws Exception {
        io.github.abdurazaaqmohammed.domain.tools.process.ProcessEntry self = entry(context.getPackageName(), "SelfApp");
        invokeConfirmForceStop(self);
        Thread.sleep(800);
        assertTrue("Self-stop guard shows no dialog", !hasDialogWindow());
    }

    @Test public void unprivilegedDialogChrome() throws Exception {
        setCachedBackend(io.github.abdurazaaqmohammed.domain.tools.process.PrivilegeMode.NONE);
        invokeConfirmForceStop(entry("com.probe.app", "ProbeApp"));
        View dialog = pollByTitle("ProbeApp", 30_000);
        assertNotNull("Unprivileged force-stop dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "unprivileged title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Unprivileged message present", message);
            assertEquals("Unprivileged message text",
                    context.getString(R.string.process_force_stop_unprivileged_msg),
                    message.getText().toString());
            assertAppFont(message, "unprivileged message");
            assertAppFont(dialog.findViewById(android.R.id.button1), "open-app-info button");
            assertAppFont(dialog.findViewById(android.R.id.button2), "cancel button");
        });
        pollUntil(() -> {
            Button positive = dialog.findViewById(android.R.id.button1);
            Button cancel = dialog.findViewById(android.R.id.button2);
            return positive != null && cancel != null && positive.isLaidOut()
                    && cancel.isLaidOut()
                    && positive.getHeight() >= dp48() && cancel.getHeight() >= dp48();
        }, "Unprivileged dialog buttons at least 48dp");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    @Test public void privilegedConfirmChrome() throws Exception {
        setCachedBackend(io.github.abdurazaaqmohammed.domain.tools.process.PrivilegeMode.ROOT);
        invokeConfirmForceStop(entry("com.probe.app", "ProbeApp"));
        View dialog = pollByTitle(
                context.getString(R.string.process_force_stop_title, "ProbeApp"), 30_000);
        assertNotNull("Privileged force-stop confirmation shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "confirm title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Confirm message present", message);
            assertEquals("Confirm message text",
                    context.getString(R.string.process_force_stop_confirm, "com.probe.app", 4242),
                    message.getText().toString());
            assertAppFont(message, "confirm message");
            assertAppFont(dialog.findViewById(android.R.id.button1), "force-stop button");
            assertAppFont(dialog.findViewById(android.R.id.button2), "cancel button");
        });
        pollUntil(() -> {
            Button positive = dialog.findViewById(android.R.id.button1);
            Button cancel = dialog.findViewById(android.R.id.button2);
            return positive != null && cancel != null && positive.isLaidOut()
                    && cancel.isLaidOut()
                    && positive.getHeight() >= dp48() && cancel.getHeight() >= dp48();
        }, "Confirm dialog buttons at least 48dp");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        setCachedBackend(io.github.abdurazaaqmohammed.domain.tools.process.PrivilegeMode.NONE);
    }

    @Test public void listScrollRestoredAcrossRecreation() throws Exception {
        seedEntries(40);
        invokeApplyFilter();
        setAutoRefresh(false);
        instrumentation.runOnMainSync(() -> {
            try {
                RecyclerView list = fieldOf(host, "list");
                list.scrollBy(0, list.getHeight() / 2);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        int[] firstBefore = {-1};
        pollUntil(() -> {
            try {
                RecyclerView list = fieldOf(host, "list");
                firstBefore[0] = ((LinearLayoutManager) list.getLayoutManager())
                        .findFirstVisibleItemPosition();
                return firstBefore[0] > 0;
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }, "List scrolled");
        final int expectedFirst = firstBefore[0];

        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                ProcessMonitorActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            ProcessMonitorActivity restored = (ProcessMonitorActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Process monitor recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        setAutoRefresh(false);
        // Let the recreated instance's own refresh land first (its short
        // real list cannot satisfy the pending target, so the pending
        // value is retained), then reseed so the restore applies once.
        pollUntil(() -> {
            try {
                Field pending = ProcessMonitorActivity.class.getDeclaredField(
                        "pendingScrollPosition");
                pending.setAccessible(true);
                Field displayed = ProcessMonitorActivity.class.getDeclaredField(
                        "displayedEntries");
                displayed.setAccessible(true);
                return pending.getInt(host) == expectedFirst
                        && displayed.get(host) instanceof List<?> list && !list.isEmpty();
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }, "Recreated refresh settled with pending retained");
        seedEntries(40);
        invokeApplyFilter();
        int[] diag = {-1, -1};
        long restoreDeadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < restoreDeadline && diag[0] != expectedFirst) {
            instrumentation.runOnMainSync(() -> {
                try {
                    RecyclerView list = fieldOf(host, "list");
                    diag[0] = ((LinearLayoutManager) list.getLayoutManager())
                            .findFirstVisibleItemPosition();
                    diag[1] = list.getAdapter() == null ? -1 : list.getAdapter().getItemCount();
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            if (diag[0] != expectedFirst) Thread.sleep(200);
        }
        assertTrue("Scroll restored after recreation (firstVisible=" + diag[0]
                + " expected=" + expectedFirst + " count=" + diag[1] + ")",
                diag[0] == expectedFirst);
    }

    private void setAutoRefresh(boolean enabled) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                ((com.google.android.material.materialswitch.MaterialSwitch)
                        fieldOf(host, "autoRefreshSwitch")).setChecked(enabled);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void seedEntries(int count) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked")
                List<io.github.abdurazaaqmohammed.domain.tools.process.ProcessEntry> all =
                        (List<io.github.abdurazaaqmohammed.domain.tools.process.ProcessEntry>) fieldOf(host, "allEntries");
                all.clear();
                for (int i = 0; i < count; i++) {
                    all.add(entry("com.probe.app" + i, "Probe" + i));
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void invokeApplyFilter() throws Exception {
        Method applyFilter = ProcessMonitorActivity.class.getDeclaredMethod("applyFilter");
        applyFilter.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                applyFilter.invoke(host);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    @SuppressWarnings("unchecked")
    private static <T> T fieldOf(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    private io.github.abdurazaaqmohammed.domain.tools.process.ProcessEntry entry(String pkg, String label) {
        return new io.github.abdurazaaqmohammed.domain.tools.process.ProcessEntry(4242, 10200,
                pkg, pkg, label, 1024, 2048, 512, false);
    }

    private void invokeConfirmForceStop(io.github.abdurazaaqmohammed.domain.tools.process.ProcessEntry entry)
            throws Exception {
        Method method = ProcessMonitorActivity.class.getDeclaredMethod(
                "confirmForceStop", io.github.abdurazaaqmohammed.domain.tools.process.ProcessEntry.class);
        method.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                method.invoke(host, entry);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void setCachedBackend(io.github.abdurazaaqmohammed.domain.tools.process.PrivilegeMode backend) throws Exception {
        Field field = ProcessMonitorActivity.class.getDeclaredField("cachedPrivilege");
        field.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                field.set(host, backend);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private boolean hasDialogWindow() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown()
                    || root == host.getWindow().peekDecorView()) continue;
            if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null) return true;
        }
        return false;
    }

    private int dp48() {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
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

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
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
