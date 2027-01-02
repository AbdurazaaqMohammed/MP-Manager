package io.github.abdu.feature.files;
import io.github.abdu.ui.files.FileSearchController;
import io.github.abdu.ui.files.MainFilesArrayAdapter;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Environment;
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

import java.io.File;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * FileSearchController dialog cluster migration (Wave C): all three
 * raw `MaterialAlertDialogBuilder` sites (file-search progress,
 * zip-search progress, XML search form) now build via
 * `BaseDialog.builder` with builder-context widget construction,
 * create + keepButtonsHorizontal, and the file's existing shared
 * app-font chrome; progress labels gain explicit app font (bold
 * count preserved). Driven legs on the real MainActivity host: the
 * XML search dialog shows and cancels, and a real file search shows
 * its migrated progress dialog whose Stop action settles it. The
 * zip-search progress dialog shares the migrated construction and
 * needs an archive pane to reach.
 */
@SdkSuppress(minSdkVersion = 29)
public class FileSearchDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private FileSearchController controller;
    private File searchFixture;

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
        controller = new FileSearchController(host);
    }

    @After public void tearDown() throws Exception {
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
        if (searchFixture != null) {
            deleteRecursively(searchFixture);
            searchFixture = null;
        }
    }

    @Test public void xmlSearchDialogShowsAndCancels() throws Exception {
        instrumentation.runOnMainSync(controller::showXmlSearchDialog);
        View dialog = pollByTitle(context.getString(R.string.xml_search), 15_000);
        assertNotNull("XML search dialog shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(instrumentation, dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void searchProgressShowsAndStopSettles() throws Exception {
        Method execute = FileSearchController.class.getDeclaredMethod(
                "executeSearch", String.class, boolean.class, boolean.class, boolean.class,
                String.class, long.class, long.class);
        execute.setAccessible(true);
        // A small pane folder ends the scan before the first poll.
        // The filler names do not match the query, so the scan visits each file.
        searchFixture = new File(Environment.getExternalStorageDirectory(),
                "Android/media/" + context.getPackageName() + "/search-progress-fixture");
        deleteRecursively(searchFixture);
        assertTrue("Fixture directory created", searchFixture.mkdirs());
        for (int d = 0; d < 30; d++) {
            File dir = new File(searchFixture, "d" + d);
            assertTrue("Fixture subdirectory created", dir.mkdirs());
            for (int n = 0; n < 100; n++) {
                assertTrue("Fixture file created", new File(dir, "item_" + n + ".txt").createNewFile());
            }
        }
        CountDownLatch bound = new CountDownLatch(1);
        instrumentation.runOnMainSync(() ->
                host.loadFolderInPaneAsync(searchFixture, true, true, bound::countDown));
        assertTrue("Fixture listing was not bound", bound.await(30, TimeUnit.SECONDS));
        pollUntil(instrumentation, () -> host.getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter,
                "List bound");
        instrumentation.runOnMainSync(() -> {
            try {
                execute.invoke(controller, "probe", true, false, false, "", 0L, 0L);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.searching), 15_000);
        assertNotNull("Search progress shown", dialog);
        View stop = dialog.findViewById(android.R.id.button1);
        assertNotNull("Stop button present", stop);
        instrumentation.runOnMainSync(stop::performClick);
        awaitDetached(instrumentation, dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(150);
        }
        return null;
    }
}
