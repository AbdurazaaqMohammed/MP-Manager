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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.apk.ApkManifestEditor;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * ApkManifestEditor feedback routing: every former
 * `Extensions.showMessage` site now routes through `MpFeedback` helpers
 * anchored at the MainActivity bottom bar. Both helper overloads are
 * driven on the real editor instance held by the pane adapter (the
 * CharSequence overload covers the computed-message sites; the res-id
 * overload covers the decode/icon/done notices).
 */
@SdkSuppress(minSdkVersion = 29)
public class ApkManifestEditorFeedbackInstrumentedTest {

    private static final String MARKER = "probe-manifest-editor-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private ApkManifestEditor editor;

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
        MainFilesArrayAdapter adapter =
                (MainFilesArrayAdapter) host.getCurrentPane().getAdapter();
        Field manifestEditor =
                MainFilesArrayAdapter.class.getDeclaredField("manifestEditor");
        manifestEditor.setAccessible(true);
        editor = (ApkManifestEditor) manifestEditor.get(adapter);
        assertTrue("Manifest editor available", editor != null);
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
        Method feedback = ApkManifestEditor.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(editor, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(instrumentation, () -> findTextInHost(MARKER) != null, "Feedback Snackbar shown");
    }

    @Test public void feedbackResOverloadShowsAnchoredSnackbar() throws Exception {
        Method feedback = ApkManifestEditor.class.getDeclaredMethod(
                "feedback", int.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(editor, R.string.icon_changed);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pollUntil(instrumentation, () -> findTextInHost(
                        context.getString(R.string.icon_changed)) != null,
                "Res-overload Snackbar shown");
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
