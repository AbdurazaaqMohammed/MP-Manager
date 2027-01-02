package io.github.abdu.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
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
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.main.ArchiveIntegrityDialog;

/**
 * ArchiveIntegrityDialog lifecycle coverage (§8.66/§8.107): the password
 * prompt stacks over the still-running progress dialog and its wrong-password
 * retry eventually delivers a report; pausing mid-check then recreating the
 * host leaves no orphaned windows and a fresh check works on the new instance.
 */
public class ArchiveIntegrityDialogInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fixtureDir;
    private final List<MainActivity> launched = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }
        fixtureDir = new File(context.getCacheDir(),
                "integrity-dialog-" + System.nanoTime());
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        activity = launchMain();
    }

    @After public void tearDown() {
        for (MainActivity launched1 : launched) {
            if (!launched1.isDestroyed()) {
                instrumentation.runOnMainSync(launched1::finish);
            }
        }
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
        deleteRecursively(fixtureDir);
    }

    @Test public void passwordPromptStacksOverProgressAndRetries() throws Exception {
        File zip = encryptedZip();

        instrumentation.runOnMainSync(() -> new ArchiveIntegrityDialog(activity,
                new DialogUtil(activity)).show(zip));

        View prompt = pollDialogWithTitle(context.getString(R.string.password), 30_000);
        assertNotNull("Password prompt shown over running check", prompt);
        assertNotNull("Progress still visible under the prompt",
                pollProgressRoot(5_000));

        enterPassword(prompt, "wrong-password");
        clickButton(prompt, android.R.id.button1);

        View retry = pollDialogWithTitle(context.getString(R.string.password), 30_000);
        assertNotNull("Wrong password re-prompts", retry);
        enterPassword(retry, "hunter2");
        clickButton(retry, android.R.id.button1);
        instrumentation.waitForIdleSync();

        View report = pollDialogWithTitle(context.getString(R.string.archive_integrity_title),
                30_000);
        assertNotNull("Integrity report shown after unlock", report);
        String expectedSummary = context.getResources().getQuantityString(
                R.plurals.archive_integrity_summary_ok, 2, 2,
                "0 B", context.getString(R.string.archive_integrity_duration, 0.0));
        // Duration/size vary; assert the stable count phrase instead.
        assertTrue("Report summary counts both entries: " + dumpTexts(report),
                dumpTexts(report).contains("2 entries verified"));
        assertEquals(expectedSummary.split(",")[0], "2 entries verified");

        clickButton(report, android.R.id.button1);
        assertNull("Report dismissed",
                pollDialogWithTitle(context.getString(R.string.archive_integrity_title), 10_000));
    }

    @Test public void pauseThenRecreateMidCheckLeavesNoOrphanWindows() throws Exception {
        File zip = manyEntriesZip(600);

        instrumentation.runOnMainSync(() -> new ArchiveIntegrityDialog(activity,
                new DialogUtil(activity)).show(zip));
        View progress = pollProgressRoot(30_000);
        assertNotNull("Progress shown", progress);

        View pauseButton = progress.findViewById(R.id.pauseButton);
        assertNotNull("Pause button present", pauseButton);
        instrumentation.runOnMainSync(pauseButton::performClick);
        instrumentation.waitForIdleSync();
        String pausedText = context.getString(R.string.progress_paused);
        assertTrue("Paused state rendered",
                pollTextInAnyRoot(pausedText, 10_000));

        MainActivity previous = activity;
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                MainActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(previous::recreate);
            Activity restored = instrumentation.waitForMonitorWithTimeout(monitor, 20_000);
            assertNotNull("Host recreated", restored);
            activity = (MainActivity) restored;
            launched.add(activity);
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        Thread.sleep(500);
        instrumentation.waitForIdleSync();
        assertTrue("No window owned by the destroyed host remains",
                findOwnedRoot(previous) == null);
        assertTrue("New host resumed", activity.getLifecycle().getCurrentState()
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED));

        // A fresh check on the new instance completes normally.
        File small = manyEntriesZip(3);
        instrumentation.runOnMainSync(() -> new ArchiveIntegrityDialog(activity,
                new DialogUtil(activity)).show(small));
        View report = pollDialogWithTitle(context.getString(R.string.archive_integrity_title),
                30_000);
        assertNotNull("Fresh report after recreation", report);
        clickButton(report, android.R.id.button1);
    }

    @Test public void pausedWorkerReleasedAfterRecreate() throws Exception {
        File zip = manyEntriesZip(600);
        instrumentation.runOnMainSync(() -> new ArchiveIntegrityDialog(activity,
                new DialogUtil(activity)).show(zip));
        View progress = pollProgressRoot(30_000);
        assertNotNull("Progress shown", progress);
        View pauseButton = progress.findViewById(R.id.pauseButton);
        assertNotNull("Pause button present", pauseButton);
        instrumentation.runOnMainSync(pauseButton::performClick);
        instrumentation.waitForIdleSync();
        assertTrue("Paused state rendered",
                pollTextInAnyRoot(context.getString(R.string.progress_paused), 10_000));

        MainActivity previous = activity;
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                MainActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(previous::recreate);
            Activity restored = instrumentation.waitForMonitorWithTimeout(monitor, 20_000);
            assertNotNull("Host recreated", restored);
            activity = (MainActivity) restored;
            launched.add(activity);
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();

        // The destroy watcher cancels the paused control: the parked checker
        // worker unwinds and its ProgressManager leaves the live registry
        // instead of parking forever on the dead host (§8.110).
        long deadline = SystemClock.uptimeMillis() + 20_000;
        boolean released = false;
        while (SystemClock.uptimeMillis() < deadline) {
            if (!liveInstancesContain(previous)) {
                released = true;
                break;
            }
            Thread.sleep(200);
        }
        assertTrue("Paused ProgressManager released after host recreation", released);
    }

    private boolean liveInstancesContain(Activity owner) {
        try {
            java.lang.reflect.Field live = io.github.abdu.util.io.ProgressManager.class
                    .getDeclaredField("liveInstances");
            live.setAccessible(true);
            java.lang.reflect.Field activityField =
                    io.github.abdu.util.io.ProgressManager.class
                            .getDeclaredField("activity");
            activityField.setAccessible(true);
            for (Object pm : (java.util.List<?>) live.get(null)) {
                if (activityField.get(pm) == owner) return true;
            }
            return false;
        } catch (Exception e) {
            throw new AssertionError("Cannot inspect liveInstances", e);
        }
    }

    private MainActivity launchMain() {
        MainActivity launched1 = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        launched.add(launched1);
        instrumentation.waitForIdleSync();
        return launched1;
    }

    private void enterPassword(View prompt, String password) {
        instrumentation.runOnMainSync(() -> {
            TextInputLayout field = find(prompt, TextInputLayout.class);
            assertNotNull("Password field present", field);
            field.getEditText().setText(password);
        });
        instrumentation.waitForIdleSync();
    }

    private View pollProgressRoot(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (root.findViewById(R.id.pauseButton) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View findOwnedRoot(Activity owner) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) == owner
                    && root.findViewById(androidx.appcompat.R.id.alertTitle) != null) {
                return root;
            }
        }
        return null;
    }

    private boolean pollTextInAnyRoot(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (findText(root, text) != null) return true;
            }
            Thread.sleep(200);
        }
        return false;
    }

    private View pollDialogWithTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private String dumpTexts(View root) {
        AtomicReference<String> out = new AtomicReference<>("");
        instrumentation.runOnMainSync(() -> {
            List<String> texts = new ArrayList<>();
            collectTexts(root, texts);
            out.set(texts.toString());
        });
        return out.get();
    }

    private static void collectTexts(View view, List<String> out) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().length() > 0) {
            out.add(textView.getText().toString());
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collectTexts(group.getChildAt(i), out);
            }
        }
    }

    private File encryptedZip() throws Exception {
        File zip = new File(fixtureDir, "encrypted-fixture.zip");
        byte[] body = "secret payload".getBytes(StandardCharsets.UTF_8);
        for (String name : new String[]{"a.txt", "b.txt"}) {
            net.lingala.zip4j.model.ZipParameters params =
                    new net.lingala.zip4j.model.ZipParameters();
            params.setFileNameInZip(name);
            params.setEncryptFiles(true);
            params.setEncryptionMethod(
                    net.lingala.zip4j.model.enums.EncryptionMethod.ZIP_STANDARD);
            params.setCompressionMethod(net.lingala.zip4j.model.enums.CompressionMethod.STORE);
            new net.lingala.zip4j.ZipFile(zip, "hunter2".toCharArray()).addStream(
                    new java.io.ByteArrayInputStream(body), params);
        }
        return zip;
    }

    private File manyEntriesZip(int entries) throws Exception {
        // Host recreation may purge cache subdirs; recreate ours on demand.
        if (!fixtureDir.isDirectory()) fixtureDir.mkdirs();
        File zip = new File(fixtureDir, "many-" + entries + "-" + System.nanoTime() + ".zip");
        byte[] body = new byte[4096];
        java.util.Arrays.fill(body, (byte) 'x');
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            for (int i = 0; i < entries; i++) {
                out.putNextEntry(new ZipEntry("f" + i + ".bin"));
                out.write(body);
                out.closeEntry();
            }
        }
        return zip;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        file.delete();
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}
