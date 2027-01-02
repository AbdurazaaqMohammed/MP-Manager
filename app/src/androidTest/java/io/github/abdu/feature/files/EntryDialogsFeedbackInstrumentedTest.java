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
import android.widget.EditText;
import android.widget.TextView;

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
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * EntryDialogs feedback routing: the activity-level former
 * `Extensions.showMessage` sites now route through static `MpFeedback`
 * helpers anchored at the MainActivity bottom bar. The two details-overload
 * sites and the recycle-bin undo action deliberately stay on `Extensions`
 * (no `MpFeedback` details/action variants exist). Driven through the
 * shared helper directly and through the real restore-name guard.
 */
@SdkSuppress(minSdkVersion = 29)
public class EntryDialogsFeedbackInstrumentedTest {

    private static final String MARKER = "probe-entry-dialogs-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fixtureBak;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so MainActivity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead(instrumentation, "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fixtureBak = new File(context.getCacheDir(), "probe.bak");
        Files.writeString(fixtureBak.toPath(), "probe backup", StandardCharsets.UTF_8);
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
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
        if (fixtureBak != null) fixtureBak.delete();
    }

    @Test public void feedbackHelperShowsAnchoredSnackbar() throws Exception {
        Method feedback = EntryDialogs.class.getDeclaredMethod(
                "feedback", Activity.class, CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(null, host, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(instrumentation, () -> findTextInHost(MARKER) != null, "Feedback Snackbar shown");
    }

    @Test public void restoreNameGuardShowsFeedbackAndStaysOpen() throws Exception {
        instrumentation.runOnMainSync(() ->
                EntryDialogs.showBackupRestoreDialog(host, host.dialogUtil, true, fixtureBak));
        View dialog = pollByTitle(context.getString(R.string.restore_backup), 30_000);
        assertNotNull("Restore dialog shown", dialog);
        Thread.sleep(2000);
        instrumentation.runOnMainSync(() -> {
            EditText input = all(dialog, EditText.class).stream().findFirst().orElse(null);
            assertNotNull("Restore name field present", input);
            input.setText("");
            View restore = dialog.findViewById(android.R.id.button1);
            assertNotNull("Restore button present", restore);
            assertTrue("Restore button click handled", restore.performClick());
        });
        pollUntil(instrumentation, () -> findTextInHost(
                        context.getString(R.string.restore_invalid_name)) != null,
                "Invalid-name feedback shown");
        assertTrue("Guard keeps the restore dialog open",
                pollByTitle(context.getString(R.string.restore_backup), 5000) != null);

        clickButton(instrumentation, dialog, android.R.id.button2);
        awaitDetached(instrumentation, dialog);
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
}
