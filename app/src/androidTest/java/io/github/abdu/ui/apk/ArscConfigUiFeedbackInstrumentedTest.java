package io.github.abdu.ui.apk;

import static org.junit.Assert.assertFalse;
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

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.domain.editor.arsc.ArscConfigOpResult;
import io.github.abdu.domain.editor.arsc.ArscConfigOpStatus;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * ArscConfigUi feedback routing: every former `Extensions.showMessage`
 * site now routes through static `MpFeedback` helpers anchored at the
 * host bottom bar. Driven through the shared helper directly and
 * through the real `handleResultToast` SAME_CONFIG path.
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscConfigUiFeedbackInstrumentedTest {

    private static final String MARKER = "probe-arsc-config-marker";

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
    }

    @Test public void feedbackHelperShowsAnchoredSnackbar() throws Exception {
        Method feedback = ArscConfigUi.class.getDeclaredMethod(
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

    @Test public void sameConfigResultShowsFeedback() throws Exception {
        // Reflection kept: handleResultToast is private; the public config
        // flows do not expose the SAME_CONFIG toast without a real session.
        Method handle = ArscConfigUi.class.getDeclaredMethod("handleResultToast",
                Activity.class, ArscConfigOpResult.class, boolean.class, Runnable.class);
        handle.setAccessible(true);
        ArscConfigOpResult sameConfig = new ArscConfigOpResult() {
            @Override public ArscConfigOpStatus status() {
                return ArscConfigOpStatus.SAME_CONFIG;
            }
            @Override public String targetLabel() {
                return "probe";
            }
            @Override public String errorDetail() {
                return null;
            }
            @Override public int entryCount() {
                return 0;
            }
        };
        boolean[] handled = {true};
        instrumentation.runOnMainSync(() -> {
            try {
                handled[0] = (Boolean) handle.invoke(null, host, sameConfig,
                        false, null);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertFalse("Same-config result reports unhandled", handled[0]);
        pollUntil(instrumentation, () -> findTextInHost(
                        context.getString(R.string.arsc_config_same)) != null,
                "Same-config feedback shown");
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
