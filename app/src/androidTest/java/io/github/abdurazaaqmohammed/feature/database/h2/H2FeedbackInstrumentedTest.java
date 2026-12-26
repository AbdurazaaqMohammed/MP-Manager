package io.github.abdurazaaqmohammed.feature.database.h2;

import io.github.abdurazaaqmohammed.ui.database.H2ViewerActivity;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.database.DatabaseRuntimeLibs;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * H2ViewerActivity feedback routing: every former `Extensions.showMessage`
 * site now routes through `MpFeedback` helpers. This programmatic layout
 * has no bottom bar, so feedback presents as a Toast; legs assert the
 * observable contracts — both helper overloads completing with the
 * activity alive, the empty-SQL guard returning without a dialog, and
 * the missing-database guard finishing through its feedback call.
 */
@SdkSuppress(minSdkVersion = 29)
public class H2FeedbackInstrumentedTest {

    private static final String MARKER = "probe-h2-marker";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fixtureDir;
    private File fixture;
    private H2ViewerActivity host;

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
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fixtureDir = new File(context.getCacheDir(), "h2-feedback-fixture");
        deleteTree(fixtureDir);
        assertTrue(fixtureDir.mkdirs());
        DatabaseRuntimeLibs.ensureH2Driver(context);
        File base = new File(fixtureDir, "people");
        try (Connection c = DriverManager.getConnection(
                "jdbc:h2:file:" + base.getAbsolutePath(), "sa", "");
             Statement s = c.createStatement()) {
            s.execute("CREATE TABLE people(id INT PRIMARY KEY, name VARCHAR(64))");
            s.execute("INSERT INTO people VALUES(1, 'ada')");
        }
        fixture = new File(fixtureDir, "people.mv.db");
        assertTrue("H2 fixture created", fixture.isFile());
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (H2ViewerActivity) instrumentation.startActivitySync(
                new Intent(context, H2ViewerActivity.class)
                        .putExtra(H2ViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                        .putExtra(H2ViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost("ada") != null, "H2 viewer loaded fixture");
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
        deleteTree(fixtureDir);
    }

    @Test public void feedbackHelpersCompleteWithoutDialog() throws Exception {
        Method byText = H2ViewerActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = H2ViewerActivity.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(host, MARKER);
                byRes.invoke(host, R.string.database_enter_sql);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertFalse("Feedback helpers show no dialog", hasDialogWindow());
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void emptySqlGuardShowsNoDialog() throws Exception {
        Method runSql = H2ViewerActivity.class.getDeclaredMethod("runSql", String.class);
        runSql.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                runSql.invoke(host, "");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertFalse("Empty-SQL guard shows no dialog", hasDialogWindow());
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void missingDatabaseGuardFinishes() throws Exception {
        // The guard finishes in onCreate, before the activity ever resumes,
        // so startActivitySync never returns; observe the launch through an
        // activity monitor instead.
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                H2ViewerActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> host.startActivity(
                new Intent(context, H2ViewerActivity.class)));
        android.app.Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("Missing-database activity launched", opened);
        pollUntil(() -> opened.isFinishing() || opened.isDestroyed(),
                "Missing-database launch finishes through its guard");
    }

    private boolean hasDialogWindow() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown()
                    || root == host.getWindow().peekDecorView()) continue;
            if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null) return true;
        }
        return false;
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

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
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

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
            return out.toString().trim();
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteTree(child);
        }
        file.delete();
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
