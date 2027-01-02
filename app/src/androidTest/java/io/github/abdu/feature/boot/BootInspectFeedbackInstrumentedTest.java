package io.github.abdu.feature.boot;
import io.github.abdu.ui.boot.BootInspectManager;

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

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;

/**
 * BootInspectManager feedback routing: the repack-success site now
 * routes through static `MpFeedback` helpers anchored at the host
 * bottom bar, with its hardcoded literal localized as
 * `boot_repacked_successfully` (en+zh+ar). The live repack leg
 * needs a boot-image fixture, so legs drive both helper overloads
 * directly on the real MainActivity host.
 */
@SdkSuppress(minSdkVersion = 29)
public class BootInspectFeedbackInstrumentedTest {

    private static final String MARKER = "probe-boot-inspect-marker";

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

    @Test public void cacheCleanupRemovesRamdiskLinkButKeepsTarget() throws Exception {
        Path target = Files.createTempDirectory(context.getFilesDir().toPath(), "boot-target-");
        Path marker = target.resolve("marker");
        Path workspace = Files.createTempDirectory(context.getCacheDir().toPath(), "boot_inspect_");
        Path link = workspace.resolve("ramdisk");
        try {
            Files.write(marker, new byte[]{1, 2, 3});
            Files.createSymbolicLink(link, target);
            assertTrue(Files.isSymbolicLink(link));
            instrumentation.runOnMainSync(host::finish);
            pollUntil(host::isDestroyed, "Host destroyed");
            assertTrue("Workspace removed", Files.notExists(workspace));
            org.junit.Assert.assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(marker));
        } finally {
            Files.deleteIfExists(link);
            Files.deleteIfExists(workspace);
            Files.deleteIfExists(marker);
            Files.deleteIfExists(target);
        }
    }

    @Test public void feedbackHelperShowsAnchoredSnackbar() throws Exception {
        Method feedback = BootInspectManager.class.getDeclaredMethod(
                "feedback", MainActivity.class, CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(null, host, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(() -> findTextInHost(MARKER) != null, "Feedback Snackbar shown");
    }

    @Test public void feedbackResHelperShowsAnchoredSnackbar() throws Exception {
        Method feedback = BootInspectManager.class.getDeclaredMethod(
                "feedback", MainActivity.class, int.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(null, host, R.string.boot_repacked_successfully);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(() -> findTextInHost(
                context.getString(R.string.boot_repacked_successfully)) != null,
                "Localized feedback Snackbar shown");
        assertTrue("Activity still alive", !host.isDestroyed());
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
}
