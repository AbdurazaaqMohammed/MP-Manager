package io.github.abdu.ui.main;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Environment;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.util.misc.SettingsAutoBackupManager;
import io.github.abdu.util.misc.SettingsBackupHelper;
import io.github.abdu.ui.main.MainActivity;

/**
 * First-run restore offer (§8.54/§8.82): the non-cancelable dialog appears over
 * MainActivity, survives Back, is re-offered after recreation, and Skip persists
 * the handled flag.
 *
 * <p>Requires the isolated regression package, all-files access on the device
 * ({@code appops set --uid <pkg> MANAGE_EXTERNAL_STORAGE allow}), and pending
 * first-run state (cleared app data); otherwise the test is skipped by assumption.
 */
@SdkSuppress(minSdkVersion = 30)
public class FirstRunSetupDialogInstrumentedTest {

    private static final String FIXTURE_JSON =
            "{\"version\":2,\"timestamp\":1700000000000,"
                    + "\"shared_preferences\":{\"fixture\":{\"enabled\":{\"t\":\"b\",\"v\":true}}}}";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences internal;
    private Map<String, ?> internalBefore;
    private File backupFile;
    private byte[] backupBefore;
    private boolean backupExisted;
    private MainActivity current;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        Assume.assumeTrue("Requires all-files access grant on the device",
                Environment.isExternalStorageManager());

        internal = context.getSharedPreferences(
                SettingsBackupHelper.INTERNAL_STATE_PREF, Context.MODE_PRIVATE);
        internalBefore = new HashMap<>(internal.getAll());
        backupFile = SettingsAutoBackupManager.getDefaultAutoBackupFile();
        backupExisted = backupFile.isFile();
        backupBefore = backupExisted ? Files.readAllBytes(backupFile.toPath()) : null;

        boolean wasHandled = internal.getBoolean("first_run_handled", false);
        internal.edit().putBoolean("first_run_handled", false)
                .putBoolean("auto_backup_init_seen", true).commit();
        if (!SettingsAutoBackupManager.shouldRunFirstStartFlow(context)) {
            internal.edit().putBoolean("first_run_handled", wasHandled).commit();
            Assume.assumeTrue(
                    "Requires pending first-run state (cleared app data before the run)", false);
        }

        File parent = backupFile.getParentFile();
        assertTrue("Backup parent must be creatable",
                parent != null && (parent.isDirectory() || parent.mkdirs()));
        Files.write(backupFile.toPath(), FIXTURE_JSON.getBytes("UTF-8"));
    }

    @After public void tearDown() throws Exception {
        try {
            MainActivity finishing = current;
            if (finishing != null) {
                instrumentation.runOnMainSync(finishing::finish);
                instrumentation.waitForIdleSync();
            }
            if (backupFile != null) {
                if (backupExisted && backupBefore != null) {
                    Files.write(backupFile.toPath(), backupBefore);
                } else if (backupFile.exists()) {
                    backupFile.delete();
                }
            }
        } finally {
            if (internal != null && internalBefore != null) {
                SharedPreferences.Editor edit = internal.edit().clear();
                for (Map.Entry<String, ?> entry : internalBefore.entrySet()) {
                    Object value = entry.getValue();
                    if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
                    else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
                    else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
                    else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
                    else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
                }
                edit.commit();
            }
        }
    }

    @Test public void restoreOfferSurvivesRecreationAndSkipPersists() throws Exception {
        Instrumentation.ActivityMonitor monitor =
                instrumentation.addMonitor(MainActivity.class.getName(), null, false);
        try {
            current = (MainActivity) instrumentation.startActivitySync(
                    new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));

            View dialog = waitForDialog(30_000);
            assertNotNull("Restore dialog shown over MainActivity", dialog);

            // Non-cancelable: Back must not dismiss it.
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            Thread.sleep(500);
            instrumentation.waitForIdleSync();
            assertNotNull("Dialog still showing after Back", pollDialog(2_000));

            // Recreation dismisses the window; the pending flow re-offers it.
            instrumentation.runOnMainSync(current::recreate);
            Activity recreated = monitor.waitForActivityWithTimeout(30_000);
            assertNotNull("MainActivity recreated", recreated);
            current = (MainActivity) recreated;

            dialog = waitForDialog(30_000);
            assertNotNull("Restore dialog re-offered after recreation", dialog);

            Button skip = findButton(dialog, context.getString(R.string.first_run_skip_action));
            assertNotNull("Skip button present", skip);
            instrumentation.runOnMainSync(skip::performClick);
            instrumentation.waitForIdleSync();

            assertNull("Dialog dismissed after Skip", waitDialogGone(10_000));
            assertTrue("Skip persists first-run handled",
                    SettingsAutoBackupManager.isFirstRunHandled(context));
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private View waitForDialog(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            View dialog = pollDialog(0);
            if (dialog != null) return dialog;
            Thread.sleep(200);
        }
        return null;
    }

    private View waitDialogGone(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (pollDialog(0) == null) return null;
            Thread.sleep(200);
        }
        return pollDialog(0);
    }

    private View pollDialog(long unusedTimeoutMs) {
        String title = context.getString(R.string.first_run_restore_title);
        for (View root : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
            // Only the current instance's dialog counts: after recreation the
            // destroyed activity's window can linger in the window list. The
            // alertTitle check pins the AppCompat dialog layout.
            if (ownerActivity(root) != current) continue;
            if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null
                    && root.findViewById(android.R.id.button1) != null
                    && root.findViewById(android.R.id.button2) != null
                    && findText(root, title) != null) {
                return root;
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

    private static Button findButton(View view, String text) {
        if (view instanceof Button button && text.equals(button.getText().toString())) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                Button found = findButton(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }
}
