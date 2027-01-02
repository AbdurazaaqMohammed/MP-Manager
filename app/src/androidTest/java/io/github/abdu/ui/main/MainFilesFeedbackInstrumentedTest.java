package io.github.abdu.ui.main;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import io.github.abdu.ui.files.MainFilesArrayAdapter;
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

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.files.FileMenuOrder;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * MainFilesArrayAdapter feedback routing: every former
 * `Extensions.showMessage` site now routes through `MpFeedback` helpers
 * anchored at the MainActivity bottom bar. Driven through the shared
 * helper directly and through the real in-archive shortcut guard of
 * `executeFileMenuAction`.
 */
@SdkSuppress(minSdkVersion = 29)
public class MainFilesFeedbackInstrumentedTest {

    private static final String MARKER = "probe-main-files-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private MainFilesArrayAdapter adapter;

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
        pollUntil(instrumentation, () -> host.getCurrentPane() != null
                        && host.getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter,
                "Pane adapter available");
        adapter = (MainFilesArrayAdapter) host.getCurrentPane().getAdapter();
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
        Method feedback = MainFilesArrayAdapter.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(adapter, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(instrumentation, () -> findTextInHost(MARKER) != null, "Feedback Snackbar shown");
    }

    @Test public void inZipShortcutGuardShowsFeedback() throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                Field inZip = MainFilesArrayAdapter.class.getDeclaredField("isInZip");
                inZip.setAccessible(true);
                inZip.setBoolean(adapter, true);
                Field selected = MainFilesArrayAdapter.class.getDeclaredField("selectedPositions");
                selected.setAccessible(true);
                @SuppressWarnings("unchecked")
                Set<Integer> positions = (Set<Integer>) selected.get(adapter);
                positions.add(0);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        boolean[] scheduled = {false};
        instrumentation.runOnMainSync(() ->
                scheduled[0] = adapter.executeFileMenuAction(FileMenuOrder.COMPRESS));
        assertTrue("Guarded action reports handled", scheduled[0]);
        pollUntil(instrumentation, () -> findTextInHost(
                        context.getString(R.string.shortcut_action_unavailable)) != null,
                "Shortcut-unavailable feedback shown");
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
