package io.github.abdu.ui.editor.arsc;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.reandroid.arsc.chunk.TypeBlock;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.editor.core.EditorLongPressHints;
import io.github.abdu.ui.editor.arsc.ArscTextActivity;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * ArscTextActivity feedback routing: every former `Extensions.showMessage`
 * site now routes through `MpFeedback` helpers. This programmatic layout
 * has no bottom bar, so presentation falls back to Toast; legs assert the
 * observable contracts — missing-session finish and the shared helper
 * completing on a real session-backed instance.
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscTextFeedbackInstrumentedTest {

    private static final String MARKER = "probe-arsc-text-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private final List<Activity> launched = new ArrayList<>();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File arscFixture;
    private Intent hostIntent;
    private ArscTextActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so the activity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        // Suppress the post-load long-press hint dialog for this editor.
        context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(EditorLongPressHints.prefKey("arsc_text"), true).commit();
        shellRead(instrumentation, "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        arscFixture = extractArsc(context);
        ArscDataPort data = ServiceLocator.get().arscDataLoader().load(arscFixture, null, null);
        TypeBlock block = firstTypeBlock(data);
        assertNotNull("Type block fixture available", block);
        instrumentation.runOnMainSync(AppFont::invalidate);
        hostIntent = ArscTextActivity.createIntent(context, data, block, "probe", null);
        host = launch(hostIntent);
        pollUntil(() -> host.getWindow() != null
                        && host.getWindow().peekDecorView() != null,
                "Arsc text UI built");
    }

    @After public void tearDown() throws Exception {
        for (Activity activity : launched) {
            if (activity != null && !activity.isDestroyed()) {
                instrumentation.runOnMainSync(activity::finish);
            }
        }
        launched.clear();
        instrumentation.waitForIdleSync();
        ArscTextActivity.discardSession(hostIntent);
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (arscFixture != null) arscFixture.delete();
    }

    @Test public void missingSessionLaunchFinishes() throws Exception {
        ArscTextActivity missing = launch(
                new Intent(context, ArscTextActivity.class));
        pollUntil(missing::isFinishing, "Missing session finishes the editor");
    }

    @Test public void feedbackHelperCompletesWithoutDialog() throws Exception {
        Method feedback = ArscTextActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(host, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertFalse("Feedback helper shows no dialog", hasDialogWindow());
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private ArscTextActivity launch(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        ArscTextActivity launchedActivity =
                (ArscTextActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        launched.add(launchedActivity);
        return launchedActivity;
    }

    private boolean hasDialogWindow() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown()
                    || root == host.getWindow().peekDecorView()) continue;
            if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null) return true;
        }
        return false;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(150);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }
}
