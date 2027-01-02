package io.github.abdu.re.apk;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.re.api.ApkSignatureDialogPort;
import io.github.abdu.re.api.ReHost;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.re.apk.ApkSignatureTools;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;

/**
 * ApkSignatureTools feedback routing: every former
 * `Extensions.showMessage` site (signed outcome, signature-removal
 * outcome, aligned-resign notice) now routes through instance
 * `MpFeedback` helpers anchored at the MainActivity bottom bar.
 * Driven through the shared helper directly and through the real
 * remove-signature failure over a garbage file.
 */
@SdkSuppress(minSdkVersion = 29)
public class ApkSignatureToolsFeedbackInstrumentedTest {

    private static final String MARKER = "probe-apk-signature-tools-marker";

    private final Instrumentation instrumentation =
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
        // Non-root startup so MainActivity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.findViewById(R.id.bottomBar) != null, "Bottom bar present");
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

    @Test public void feedbackHelperShowsAnchoredSnackbar() throws Exception {
        ApkSignatureTools tools = new ApkSignatureTools(
                host, new HostDialogPort(host), true);
        Method feedback = ApkSignatureTools.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(tools, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(() -> findTextInHost(MARKER) != null, "Feedback Snackbar shown");
    }

    @Test public void garbageApkRemoveSignatureShowsFeedback() throws Exception {
        java.io.File garbage = new java.io.File(context.getCacheDir(), "probe-garbage.apk");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(garbage)) {
            out.write("not an apk".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        try {
            ApkSignatureTools tools = new ApkSignatureTools(
                    host, new HostDialogPort(host), true);
            instrumentation.runOnMainSync(() -> tools.removeSignature(garbage));
            pollUntil(() -> findTextInHost(context.getString(
                    R.string.failed_to_remove_signature)) != null,
                    "Remove-signature-failed feedback shown");
            assertTrue("Activity still alive", !host.isDestroyed());
        } finally {
            garbage.delete();
        }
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

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(120);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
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

    /**
     * Port adapter for the live host. Feedback anchors at the bottom
     * bar through {@code host.feedback}, the same path production uses.
     * Dialog launch methods are no-ops because these tests assert only
     * feedback text via {@code findTextInHost}.
     */
    private static final class HostDialogPort implements ApkSignatureDialogPort {

        private final MainActivity host;

        HostDialogPort(MainActivity host) {
            this.host = host;
        }

        @Override public void showSignatureInfo(ReHost context, File apkFile) { }

        @Override public void showSignatureKeyDialog(ReHost context, File apk, boolean flag) { }

        @Override public void showSignFeedback(ReHost context, CharSequence message) {
            host.feedback(message);
        }

        @Override public MaterialAlertDialogBuilder getDialogBuilder() {
            return host.hostDialogBuilder();
        }

        @Override public void showStyledDialog(MaterialAlertDialogBuilder builder) { }
    }
}
