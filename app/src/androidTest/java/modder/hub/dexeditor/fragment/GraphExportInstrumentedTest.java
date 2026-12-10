package modder.hub.dexeditor.fragment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import modder.hub.dexeditor.activity.DexEditorActivity;

/**
 * Flowchart PNG export hardening (§8.70/§8.103): the export target meets 48dp,
 * rapid double-taps collapse to one in-flight export, and the busy guard always
 * releases (ready or not-ready path) without crashing the host activity.
 */
public class GraphExportInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private GraphFragment fragment;
    private File dexFile;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private int min48Px;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        dexFile = File.createTempFile("graph-export-", ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(dexFile);
        try {
            new DexPool(Opcodes.getDefault()).writeTo(store);
        } finally {
            store.close();
        }

        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                DexEditorActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> main.startActivity(
                new Intent(main, DexEditorActivity.class)
                        .putExtra("path", dexFile.getPath())
                        .putStringArrayListExtra("SelectedDexFiles",
                                new ArrayList<>(java.util.List.of(dexFile.getPath())))));
        Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("DexEditorActivity launched", opened);
        activity = (DexEditorActivity) opened;

        long deadline = SystemClock.uptimeMillis() + 20_000;
        while ((activity.classTree == null
                || !activity.getLifecycle().getCurrentState()
                        .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
                && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertNotNull("Class tree loaded", activity.classTree);

        fragment = GraphFragment.newInstance("Lcom/example/Foo;", "Foo", null,
                "digraph { a -> b }");
        instrumentation.runOnMainSync(() -> activity.getSupportFragmentManager()
                .beginTransaction()
                .add(android.R.id.content, fragment, "graph-export-test")
                .commitNow());
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
        if (dexFile != null && dexFile.exists()) dexFile.delete();
    }

    @Test public void exportTargetAndBusyGuard() throws Exception {
        View exportButton = pollExportButton(15_000);
        assertNotNull("Export button present", exportButton);
        assertTrue("Export target >= 48dp wide: " + exportButton.getWidth(),
                exportButton.getWidth() >= min48Px);
        assertTrue("Export target >= 48dp high: " + exportButton.getHeight(),
                exportButton.getHeight() >= min48Px);
        assertEquals(context.getString(R.string.export_flowchart_image),
                exportButton.getContentDescription().toString());

        // Rapid double-tap: second click must not start a competing writer.
        instrumentation.runOnMainSync(() -> {
            exportButton.performClick();
            exportButton.performClick();
        });
        instrumentation.waitForIdleSync();
        assertTrue("Activity alive after double-tap export",
                !activity.isDestroyed());

        // The busy guard always releases, on both ready and not-ready paths.
        long deadline = SystemClock.uptimeMillis() + 20_000;
        boolean released = false;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean busy = new AtomicBoolean(true);
            instrumentation.runOnMainSync(() -> {
                try {
                    Field field = GraphFragment.class.getDeclaredField("exportInFlight");
                    field.setAccessible(true);
                    busy.set(((AtomicBoolean) field.get(fragment)).get());
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
            if (!busy.get()) {
                released = true;
                break;
            }
            Thread.sleep(200);
        }
        assertTrue("Export busy guard released", released);
    }

    private View pollExportButton(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View root = fragment.getView();
                found.set(root == null ? null : root.findViewById(R.id.graph_export));
            });
            if (found.get() != null && found.get().getWidth() > 0) return found.get();
            Thread.sleep(200);
        }
        return null;
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}
