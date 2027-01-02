package io.github.abdu.ui.main;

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
import io.github.abdu.domain.settings.navigation.BottomBarItem;
import io.github.abdu.domain.settings.navigation.BottomBarKind;
import io.github.abdu.ui.files.BottomBarButtonCatalog;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.main.BottomBarViewBinder;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * BottomBarViewBinder feedback routing: both shortcut-unavailable
 * sites in `executeTap` now route through instance `MpFeedback`
 * helpers anchored at the bottom bar. Driven through the shared
 * helper directly and through the real RIGHT-branch guard (unknown
 * right-menu action id returns unhandled).
 */
@SdkSuppress(minSdkVersion = 29)
public class BottomBarViewBinderFeedbackInstrumentedTest {

    private static final String MARKER = "probe-bottom-bar-binder-marker";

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
        BottomBarViewBinder binder = new BottomBarViewBinder(host);
        Method feedback = BottomBarViewBinder.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(binder, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(instrumentation, () -> findTextInHost(MARKER) != null, "Feedback Snackbar shown");
    }

    @Test public void unavailableRightActionShowsFeedback() throws Exception {
        BottomBarViewBinder binder = new BottomBarViewBinder(host);
        Method executeTap = BottomBarViewBinder.class.getDeclaredMethod("executeTap",
                BottomBarButtonCatalog.BarScope.class, BottomBarItem.class);
        executeTap.setAccessible(true);
        BottomBarItem item = new BottomBarItem(
                BottomBarKind.RIGHT, "probe-nonexistent-action");
        instrumentation.runOnMainSync(() -> {
            try {
                executeTap.invoke(binder, BottomBarButtonCatalog.BarScope.NORMAL, item);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(instrumentation, () -> findTextInHost(
                context.getString(R.string.shortcut_action_unavailable)) != null,
                "Shortcut-unavailable feedback shown");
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
