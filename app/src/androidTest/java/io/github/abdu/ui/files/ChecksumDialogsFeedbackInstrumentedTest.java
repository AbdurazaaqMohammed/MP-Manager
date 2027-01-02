package io.github.abdu.ui.files;

import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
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

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.files.ChecksumDialogs;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * ChecksumDialogs feedback routing: every former
 * `Extensions.showMessage` site (same-folder guard,
 * unsupported-filename guard, generated outcome) now routes through
 * instance `MpFeedback` helpers anchored at the host bottom bar.
 * Driven through the shared helper directly and through the real
 * same-folder guard (files from two directories).
 */
@SdkSuppress(minSdkVersion = 29)
public class ChecksumDialogsFeedbackInstrumentedTest {

    private static final String MARKER = "probe-checksum-dialogs-marker";
    private static final String PROBE_PATH = "/probe/hidden/path";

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
        shellRead(instrumentation, "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(instrumentation, () -> host.findViewById(R.id.bottomBar) != null, "Bottom bar present");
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
        ChecksumDialogs dialogs = new ChecksumDialogs(
                host, new io.github.abdu.ui.common.util.DialogUtil(host));
        Method feedback = ChecksumDialogs.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(dialogs, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(instrumentation, () -> findTextInHost(MARKER) != null, "Feedback Snackbar shown");
    }

    @Test public void differentFoldersGuardShowsFeedback() throws Exception {
        Class<?> controllerClass = Class.forName(
                "io.github.abdu.ui.files.ChecksumSaveController");
        java.lang.reflect.Constructor<?> ctor = controllerClass.getDeclaredConstructor(
                android.app.Activity.class);
        ctor.setAccessible(true);
        Object controller = ctor.newInstance(host);
        Method generate = controllerClass.getDeclaredMethod(
                "generateChecksumFile", java.util.List.class, String.class);
        generate.setAccessible(true);
        java.io.File cache = context.getCacheDir();
        java.util.List<java.io.File> files = java.util.List.of(
                new java.io.File(cache, "d1/a.txt"),
                new java.io.File(cache, "d2/b.txt"));
        instrumentation.runOnMainSync(() -> {
            try {
                generate.invoke(controller, files, "sfv");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(instrumentation, () -> findTextInHost(context.getString(
                R.string.checksum_same_folder_required)) != null,
                "Same-folder feedback shown");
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
}
