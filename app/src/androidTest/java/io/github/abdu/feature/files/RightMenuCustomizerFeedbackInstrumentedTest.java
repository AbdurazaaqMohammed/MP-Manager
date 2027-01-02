package io.github.abdu.feature.files;
import io.github.abdu.ui.files.RightMenuCustomizer;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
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

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.files.FileMenuCustomizer;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * RightMenuCustomizer feedback routing: the menu-order-reset site in
 * the customizer dialog now routes through static `MpFeedback`
 * helpers anchored at the host bottom bar. Driven through the shared
 * helper directly and through the real dialog reset action.
 */
@SdkSuppress(minSdkVersion = 29)
public class RightMenuCustomizerFeedbackInstrumentedTest {

    private static final String MARKER = "probe-right-menu-customizer-marker";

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
        Method feedback = FileMenuCustomizer.class.getDeclaredMethod(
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

    @Test public void resetActionShowsFeedback() throws Exception {
        instrumentation.runOnMainSync(() -> RightMenuCustomizer.show(host, null));
        instrumentation.waitForIdleSync();
        View dialog = pollDialog(context.getString(R.string.customize_right_menu), 30_000);
        assertNotNull("Customizer dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            View reset = null;
            for (TextView candidate : all(dialog, TextView.class)) {
                if (context.getString(R.string.reset).contentEquals(candidate.getText())) {
                    reset = candidate;
                    break;
                }
            }
            assertNotNull("Reset button present", reset);
            assertTrue("Reset click handled", reset.performClick());
        });
        instrumentation.waitForIdleSync();
        pollUntil(instrumentation, () -> findTextInHost(context.getString(R.string.menu_order_reset)) != null,
                "Menu-order-reset feedback shown");
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            if (SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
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

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
    }
}
