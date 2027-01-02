package io.github.abdu.feature.apk;

import io.github.abdu.ui.apk.MergeUtilHost;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import io.github.abdu.ui.apk.MergeUtil;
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
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * MergeUtil feedback routing: every former `Extensions.showMessage`
 * site (no-splits guard, merged-saved outcomes, OOM notice) now
 * routes through static `MpFeedback` helpers anchored at the host
 * bottom bar. Driven through the shared helper directly and through
 * the real antisplit entry over an empty zip.
 */
@SdkSuppress(minSdkVersion = 29)
public class MergeUtilFeedbackInstrumentedTest {

    private static final String MARKER = "probe-merge-util-marker";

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
        Method feedback = MergeUtil.class.getDeclaredMethod(
                "feedback", MergeUtilHost.class, CharSequence.class);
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

    @Test public void emptyZipShowsNoSplitsFeedback() throws Exception {
        java.io.File emptyZip = new java.io.File(context.getCacheDir(), "probe-empty.zip");
        try (java.util.zip.ZipOutputStream out =
                     new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(emptyZip))) {
            // no entries
        }
        try {
            MergeUtil.showAntisplitDialog(emptyZip, host);
            pollUntil(instrumentation, () -> findTextInHost(
                    context.getString(R.string.antisplit_no_splits)) != null,
                    "No-splits feedback shown");
            assertTrue("Activity still alive", !host.isDestroyed());
        } finally {
            emptyZip.delete();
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
}
