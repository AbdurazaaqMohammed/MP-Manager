package io.github.abdurazaaqmohammed.feature.apk.flutter;
import io.github.abdu.ui.apk.flutter.FlutterToolsDialog;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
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

import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * FlutterToolsDialog feedback routing: every former
 * `Extensions.showMessage` site now routes through static `MpFeedback`
 * helpers anchored at the host bottom bar. Driven through the shared
 * helper directly and through the real library patch-failure path.
 */
@SdkSuppress(minSdkVersion = 29)
public class FlutterToolsFeedbackInstrumentedTest {

    private static final String MARKER = "probe-flutter-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File bogusLib;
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
        bogusLib = new File(context.getCacheDir(), "probe-libflutter.so");
        Files.writeString(bogusLib.toPath(), "not an elf library", StandardCharsets.UTF_8);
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
        if (bogusLib != null) bogusLib.delete();
    }

    @Test public void feedbackHelperShowsAnchoredSnackbar() throws Exception {
        Method feedback = FlutterToolsDialog.class.getDeclaredMethod(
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

    @Test public void patchLibraryFailureShowsFeedback() throws Exception {
        Method patch = FlutterToolsDialog.class.getDeclaredMethod(
                "performSslBypassLibrary", Activity.class, File.class);
        patch.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                patch.invoke(null, host, bogusLib);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(instrumentation, () -> findTextContainingInHost(host, "Patch failed:") != null
                        || findTextContainingInHost(host, "Error:") != null,
                "Patch failure feedback shown");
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
}
