package io.github.abdu.feature.system.shell;
import io.github.abdu.ui.system.shell.ShellSafetyGateDialog;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.privilege.api.DeadManProtectionManager;
import io.github.abdu.privilege.api.ShellCommandAuditor;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * ShellSafetyGateDialog countdown gate (Wave B): builder-context body with
 * app fonts and a bounded scroll; the mandatory countdown disables the
 * positive action until it finishes with the run-anyway label, Cancel
 * routes to the cancellation callback, and an inactive guard proceeds
 * without any dialog. Driven with a {@code reboot} command, which the
 * auditor flags as a high-risk power finding.
 */
@SdkSuppress(minSdkVersion = 29)
public class ShellSafetyGateDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead(instrumentation, "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "shell-gate-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        setGuardActive(true);
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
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
        if (fontFile != null) fontFile.delete();
    }

    @Test public void countdownEnablesThenProceeds() throws Exception {
        AtomicBoolean proceeded = new AtomicBoolean();
        AtomicBoolean cancelled = new AtomicBoolean();
        ShellSafetyGateDialog.confirmExecution(host, "reboot", null,
                () -> proceeded.set(true), () -> cancelled.set(true));
        View dialog = pollByTitle(context.getString(R.string.shell_guard_title), 30_000);
        assertNotNull("Shell gate shown", dialog);

        TextView details = findTextContaining(dialog, "Device reboot/power (reboot)");
        assertNotNull("Audit finding rendered", details);
        assertAppFontOnMain(details, "gate details");
        TextView hint = findTextContaining(dialog, context.getString(
                R.string.shell_guard_countdown_hint, ShellCommandAuditor.COUNTDOWN_SECONDS));
        assertNotNull("Countdown hint rendered", hint);
        assertAppFontOnMain(hint, "countdown hint");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "gate title");
            assertAppFont(dialog.findViewById(android.R.id.button2), "gate cancel");
        });

        NestedScrollView scroll = climbScroll(details);
        assertNotNull("Bounded scroll body present", scroll);
        NestedScrollView boundedScroll = scroll;
        pollUntil(() -> boundedScroll.getHeight() > 0 && boundedScroll.isLaidOut(),
                "Gate body laid out");
        int cap55 = Math.round(
                context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        assertTrue("Scroll body respects the 55% cap (height=" + boundedScroll.getHeight()
                        + ", cap=" + cap55 + ")",
                boundedScroll.getHeight() <= cap55 + 2);

        pollUntil(() -> {
            Button positive = dialog.findViewById(android.R.id.button1);
            return positive != null && positive.isEnabled()
                    && context.getString(R.string.shell_guard_run_anyway)
                            .contentEquals(positive.getText());
        }, "Positive enables with the run-anyway label after the countdown");
        clickButton(instrumentation, dialog, android.R.id.button1);
        awaitDetached(instrumentation, dialog);
        assertTrue("Countdown completion proceeds", proceeded.get());
        assertFalse("Proceed does not cancel", cancelled.get());
    }

    @Test public void countdownCancelRoutesToCallback() throws Exception {
        AtomicBoolean proceeded = new AtomicBoolean();
        AtomicBoolean cancelled = new AtomicBoolean();
        ShellSafetyGateDialog.confirmExecution(host, "reboot", null,
                () -> proceeded.set(true), () -> cancelled.set(true));
        View dialog = pollByTitle(context.getString(R.string.shell_guard_title), 30_000);
        assertNotNull("Shell gate shown", dialog);
        pollUntil(() -> {
            Button positive = dialog.findViewById(android.R.id.button1);
            return positive != null && !positive.isEnabled();
        }, "Positive disabled during countdown");
        clickButton(instrumentation, dialog, android.R.id.button2);
        awaitDetached(instrumentation, dialog);
        assertTrue("Cancel routes to the cancellation callback", cancelled.get());
        assertFalse("Cancel does not proceed", proceeded.get());
    }

    @Test public void inactiveGuardProceedsWithoutDialog() throws Exception {
        setGuardActive(false);
        AtomicBoolean proceeded = new AtomicBoolean();
        ShellSafetyGateDialog.confirmExecution(host, "reboot", null,
                () -> proceeded.set(true), () -> { });
        pollUntil(proceeded::get, "Inactive guard proceeds immediately");
        Thread.sleep(1_000);
        assertTrue("No gate dialog for an inactive guard",
                pollByTitle(context.getString(R.string.shell_guard_title), 1) == null);
    }

    private void setGuardActive(boolean active) {
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putBoolean(DeadManProtectionManager.PREF_DEAD_MAN_ENABLED, active)
                .putBoolean(DeadManProtectionManager.PREF_DEAD_MAN_SCRIPT_AUDIT, active)
                .commit()));
    }

    private void assertAppFontOnMain(TextView view, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertAppFont(view, role));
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
            Thread.sleep(200);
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
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }
}
