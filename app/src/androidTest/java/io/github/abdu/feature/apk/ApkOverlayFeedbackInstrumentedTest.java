package io.github.abdu.feature.apk;

import io.github.abdu.ui.apk.ApkOverlayTools;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.common.util.UIHelper;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;

/**
 * ApkOverlayTools feedback routing: every former `Extensions.showMessage`
 * site now routes through `MpFeedback` anchored at the MainActivity bottom
 * bar, and the fourteen formerly hardcoded messages are localized resources.
 * Driven through the shared helper directly and through the real
 * no-activities guard in `showAddToastDialog`. The advanced-widget
 * preview's missing-image placeholder resolves `colorSurfaceVariant`.
 */
@SdkSuppress(minSdkVersion = 29)
public class ApkOverlayFeedbackInstrumentedTest {

    private static final String MARKER = "probe-feedback-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File plainFile;
    private MainActivity host;
    private ApkOverlayTools tools;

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
        plainFile = new File(context.getCacheDir(), "overlay-probe.txt");
        Files.writeString(plainFile.toPath(), "not an apk", StandardCharsets.UTF_8);
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        tools = new ApkOverlayTools(host, null, new UIHelper(host), true);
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
        if (plainFile != null) plainFile.delete();
    }

    @Test public void feedbackHelperShowsAnchoredSnackbar() throws Exception {
        Method feedback = ApkOverlayTools.class.getDeclaredMethod("feedback", CharSequence.class);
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

    @Test public void noActivitiesGuardShowsLocalizedFeedback() throws Exception {
        instrumentation.runOnMainSync(() ->
                tools.showAddToastDialog(plainFile, plainFile.getAbsolutePath()));
        pollUntil(() -> findTextInHost(context.getString(R.string.overlay_no_activities)) != null,
                "No-activities feedback shown");
    }

    @Test public void imagePlaceholderColorResolvesSurfaceVariant() throws Exception {
        Method placeholder = ApkOverlayTools.class.getDeclaredMethod(
                "imagePlaceholderColor", Context.class);
        placeholder.setAccessible(true);
        int[] resolved = {-1};
        instrumentation.runOnMainSync(() -> {
            try {
                resolved[0] = (Integer) placeholder.invoke(null, host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertEquals("Missing-image placeholder uses colorSurfaceVariant token",
                MaterialColors.getColor(host,
                        com.google.android.material.R.attr.colorSurfaceVariant, 0xFF9E9E9E),
                resolved[0]);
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
