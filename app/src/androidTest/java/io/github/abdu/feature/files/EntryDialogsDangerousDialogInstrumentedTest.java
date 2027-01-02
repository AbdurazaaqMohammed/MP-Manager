package io.github.abdu.feature.files;
import io.github.abdu.ui.files.EntryDialogs;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * EntryDialogs dangerous-directory confirm migration (Wave C): the
 * remaining raw `MaterialAlertDialogBuilder` site (key-directory
 * delete warning) now builds via `BaseDialog.builder` +
 * `DialogUtil.showStyled` with shared app-font chrome. Driven
 * leg on the real MainActivity host: the delete confirmation for a
 * `/data/data/...` probe path routes Yes into the migrated
 * dangerous-directory warning, and Cancel dismisses it without
 * running the delete. Dead-man confirmation is disabled in prefs so
 * the key-directory guard is the one exercised.
 */
@SdkSuppress(minSdkVersion = 29)
public class EntryDialogsDangerousDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so MainActivity never blocks on a su grant dialog;
        // dead-man confirmation off so the key-directory guard is reached.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putBoolean("dead_man_protection_enabled", false)
                .commit()));
        shellRead(instrumentation, "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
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

    @Test public void dangerousDirectoryConfirmShowsAndCancels() throws Exception {
        EntryDialogs.State emptyState = new EntryDialogs.State() {
            @Override public Object[] values() {
                return new Object[0];
            }

            @Override public Set<Integer> selectedPositions() {
                return Collections.emptySet();
            }

            @Override public boolean isInZip() {
                return false;
            }

            @Override public String currentZipPath() {
                return null;
            }

            @Override public void clearSelection() {
            }
        };
        EntryDialogs dialogs = new EntryDialogs(host, host.dialogUtil, true, null, emptyState);
        File keyDirFile = new File("/data/data/com.probe/probe.txt");
        instrumentation.runOnMainSync(() ->
                dialogs.showDeleteDialog(0, keyDirFile, null, false));
        View deleteDialog = pollByTitle(context.getString(R.string.warning), 15_000);
        assertNotNull("Delete confirmation shown", deleteDialog);
        View yes = deleteDialog.findViewById(android.R.id.button1);
        assertNotNull("Yes button present", yes);
        instrumentation.runOnMainSync(yes::performClick);
        View warning = pollByTitle(context.getString(R.string.warning_dangerous_directory), 15_000);
        assertNotNull("Dangerous-directory confirm shown", warning);
        View cancel = warning.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(instrumentation, warning);
        assertTrue("Activity still alive", !host.isDestroyed());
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
}
