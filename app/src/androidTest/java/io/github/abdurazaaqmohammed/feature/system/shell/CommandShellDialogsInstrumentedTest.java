package io.github.abdurazaaqmohammed.feature.system.shell;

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
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.system.shell.CommandShellActivity;

/**
 * Command shell dialogs (§8.65/§8.96): the deduped stop-confirm back-press
 * dialog (both branches), clear-all confirmation, and Termux feedback routing.
 * Process state is seeded reflectively; no shell process is started. Also
 * covers the migrated examples/list dialogs (custom-title shell list layout,
 * builder-context inflation) and the run-script confirm.
 */
@SdkSuppress(minSdkVersion = 29)
public class CommandShellDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private CommandShellActivity activity;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;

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
        activity = (CommandShellActivity) instrumentation.startActivitySync(
                new Intent(context, CommandShellActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
        assertTrue("Shell resumed", activity.getLifecycle().getCurrentState()
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED));
    }

    @After public void tearDown() {
        if (activity != null && !activity.isDestroyed()) {
            instrumentation.runOnMainSync(() -> activity.finish());
            instrumentation.waitForIdleSync();
        }
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
    }

    @Test public void commandDraftRestoredAcrossRecreation() throws Exception {
        instrumentation.runOnMainSync(() -> {
            android.widget.EditText command = (android.widget.EditText) getField("commandEdit");
            command.setText("echo probe-draft");
        });
        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                CommandShellActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(activity::recreate);
            CommandShellActivity restored = (CommandShellActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Shell recreated", restored);
            activity = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        long deadline = SystemClock.uptimeMillis() + 15_000;
        android.widget.EditText restoredCommand = null;
        while (SystemClock.uptimeMillis() < deadline) {
            final android.widget.EditText current =
                    (android.widget.EditText) getField("commandEdit");
            boolean[] ok = {false};
            if (current != null) {
                instrumentation.runOnMainSync(() -> ok[0] = current.getText() != null
                        && "echo probe-draft".contentEquals(current.getText()));
            }
            if (ok[0]) {
                restoredCommand = current;
                break;
            }
            Thread.sleep(200);
        }
        assertNotNull("Command draft restored", restoredCommand);
    }

    @Test public void stopConfirmBranchesAndClearAll() throws Exception {
        // Running, not yet stopped: Cancel keeps the activity alive.
        setBooleanField("isProcessRunning", true);
        setBooleanField("userStopped", false);
        instrumentation.runOnMainSync(activity::onBackPressed);
        View dialog = pollDialog(context.getString(R.string.command_shell), 15_000);
        assertNotNull("Stop-confirm dialog shown", dialog);
        assertNotNull("Stop-confirm message present",
                findText(dialog, context.getString(R.string.shell_stop_confirm)));
        clickButton(dialog, android.R.id.button2);
        assertNull("Dialog dismissed by Cancel",
                pollDialog(context.getString(R.string.command_shell), 10_000));
        assertTrue("Activity survives Cancel",
                !activity.isFinishing() && !activity.isDestroyed());

        // Clear-all: Cancel keeps seeded output, Yes clears it.
        TextView output = (TextView) getField("terminalOutputTv");
        assertNotNull("Terminal output present", output);
        instrumentation.runOnMainSync(() -> output.setText("seed output"));
        View clearBtn = activity.findViewById(R.id.clear);
        assertNotNull("Clear button present", clearBtn);
        instrumentation.runOnMainSync(clearBtn::performClick);
        View clearDialog = pollDialog(context.getString(R.string.clear_all), 15_000);
        assertNotNull("Clear-all dialog shown", clearDialog);
        clickButton(clearDialog, android.R.id.button2);
        assertEquals("seed output", output.getText().toString());

        instrumentation.runOnMainSync(clearBtn::performClick);
        clearDialog = pollDialog(context.getString(R.string.clear_all), 15_000);
        assertNotNull("Clear-all dialog re-shown", clearDialog);
        clickButton(clearDialog, android.R.id.button1);
        instrumentation.waitForIdleSync();
        assertEquals("Output cleared after Yes", "", output.getText().toString());
    }

    @Test public void stoppedBranchYesFinishesAndTermuxFeedbackSafe() throws Exception {
        setBooleanField("isProcessRunning", true);
        setBooleanField("userStopped", true);
        instrumentation.runOnMainSync(activity::onBackPressed);
        View dialog = pollDialog(context.getString(R.string.command_shell), 15_000);
        assertNotNull("Stop-confirm dialog shown for stopped run", dialog);
        clickButton(dialog, android.R.id.button1);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (!activity.isDestroyed() && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertTrue("Yes on stopped run finishes the activity", activity.isDestroyed());
    }

    @Test public void termuxNotInstalledFeedbackDoesNotCrash() throws Exception {
        // Termux is absent on the emulator: the entry point must route its
        // feedback through MpFeedback and return without effect.
        AssumePackageAbsent:
        {
            try {
                context.getPackageManager().getPackageInfo(
                        TerminalKeyMapper.TERMUX_PACKAGE, 0);
                org.junit.Assume.assumeTrue("Termux present; not-installed path n/a", false);
            } catch (Exception expected) {
                // fall through
            }
        }
        instrumentation.runOnMainSync(() -> invokePrivate("openTermuxWithCommand"));
        instrumentation.waitForIdleSync();
        assertTrue("Activity alive after Termux feedback",
                !activity.isDestroyed());
    }

    @Test public void examplesDialogShowsAndCancelDismisses() throws Exception {
        Method show = CommandShellActivity.class.getDeclaredMethod("showExamplesDialog");
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(activity);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollWindowWithText(context.getString(R.string.examples), 15_000);
        assertNotNull("Examples dialog shown", dialog);
        View cancel = dialog.findViewById(R.id.cancel);
        assertNotNull("Examples cancel present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !activity.isDestroyed());
    }

    @Test public void listDialogShowsAndCancelDismisses() throws Exception {
        Method show = CommandShellActivity.class.getDeclaredMethod(
                "showListDialog", String.class, int.class, java.util.List.class,
                Class.forName("io.github.abdurazaaqmohammed.ui.system.shell."
                        + "CommandShellActivity$DialogItemCallback"));
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(activity, "Probe List", android.R.drawable.ic_dialog_info,
                        Collections.singletonList("one"), null);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollWindowWithText("Probe List", 15_000);
        assertNotNull("List dialog shown", dialog);
        View cancel = dialog.findViewById(R.id.cancel);
        assertNotNull("List cancel present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !activity.isDestroyed());
    }

    @Test public void runScriptConfirmShowsAndCancels() throws Exception {
        Method onFileClick = CommandShellActivity.class.getDeclaredMethod("onFileClicked", File.class);
        onFileClick.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                onFileClick.invoke(activity, new File("/probe/script.sh"));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollDialog(context.getString(R.string.run_script), 15_000);
        assertNotNull("Run-script confirm shown", dialog);
        clickButton(dialog, android.R.id.button2);
        assertNull("Run-script dialog dismissed by Cancel",
                pollDialog(context.getString(R.string.run_script), 3_000));
        assertTrue("Activity still alive", !activity.isDestroyed());
    }

    private View pollWindowWithText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity || !root.isShown() || !root.isLaidOut()
                        || root == activity.getWindow().peekDecorView()) continue;
                if (findText(root, text) != null) return root;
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

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null
                        && findText(root, title) != null) {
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

    private Object getField(String name) {
        try {
            Field field = CommandShellActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(activity);
        } catch (Exception e) {
            throw new AssertionError("Cannot read field " + name, e);
        }
    }

    private void setBooleanField(String name, boolean value) {
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = CommandShellActivity.class.getDeclaredField(name);
                field.setAccessible(true);
                field.setBoolean(activity, value);
            } catch (Exception e) {
                throw new AssertionError("Cannot set field " + name, e);
            }
        });
    }

    private void invokePrivate(String method) {
        try {
            Method m = CommandShellActivity.class.getDeclaredMethod(method);
            m.setAccessible(true);
            m.invoke(activity);
        } catch (Exception e) {
            throw new AssertionError("Invocation failed: " + method, e);
        }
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

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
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
