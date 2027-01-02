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
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.main.FtpFilesArrayAdapter;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * FtpFilesArrayAdapter feedback routing: every former
 * `Extensions.showMessage` site (rename/delete outcomes, uploading
 * notice) now routes through instance `MpFeedback` helpers anchored
 * at the MainActivity bottom bar. Driven through the shared helpers
 * on a real adapter wired to the host, plus the real upload entry
 * guard (null client throws after the uploading feedback is shown).
 */
@SdkSuppress(minSdkVersion = 29)
public class FtpAdapterFeedbackInstrumentedTest {

    private static final String MARKER = "probe-ftp-adapter-marker";
    private static final String PROBE_PATH = "/probe-upload.txt";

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
        FtpFilesArrayAdapter adapter = new FtpFilesArrayAdapter(
                host, new io.github.abdu.feature.ftp.FTPFileWrapper[0], true, null);
        Method feedback = FtpFilesArrayAdapter.class.getDeclaredMethod(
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

    @Test public void uploadEntryShowsFeedbackBeforeClientCall() throws Exception {
        FtpFilesArrayAdapter adapter = new FtpFilesArrayAdapter(
                host, new io.github.abdu.feature.ftp.FTPFileWrapper[0], true, null);
        java.io.File probe = new java.io.File(context.getCacheDir(), "probe-upload.txt");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(probe)) {
            out.write("probe".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        String expected = context.getString(R.string.uploading, probe.getName());
        boolean[] threw = {false};
        instrumentation.runOnMainSync(() -> {
            try {
                adapter.uploadFiles(List.of(probe));
            } catch (RuntimeException | Error e) {
                // Null FTP client: the uploading feedback is shown before
                // the client call dereferences it.
                threw[0] = true;
            }
        });
        assertTrue("Null client throws after feedback", threw[0]);
        pollUntil(instrumentation, () -> findTextInHost(expected) != null, "Uploading feedback shown");
        assertTrue("Activity still alive", !host.isDestroyed());
        probe.delete();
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
