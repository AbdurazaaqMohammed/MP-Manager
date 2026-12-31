package io.github.abdurazaaqmohammed.ui.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

import io.github.abdurazaaqmohammed.MPManager.R;

/** Regression coverage for row menus opened with multi-selection indices. */
@SdkSuppress(minSdkVersion = 29)
public class MainFilesRowMenuSelectionInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File testDir;

    @Before
    public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();

        testDir = new File(context.getCacheDir(), "row-menu-test-" + System.nanoTime());
        assertTrue(testDir.mkdirs());
        for (String name : new String[]{"alpha.txt", "beta.txt", "gamma.txt"}) {
            try (FileOutputStream out = new FileOutputStream(new File(testDir, name))) {
                out.write("sample".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        }

        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        onMain(() -> host.loadFolderInPane(testDir, true, false));
        assertTrue("Three files plus parent row listed", pollMain(10_000, () -> {
            RecyclerView rv = host.findViewById(R.id.listViewPane1);
            return rv.getAdapter() instanceof MainFilesArrayAdapter a && a.values.length == 4;
        }));
    }

    @After
    public void tearDown() throws Exception {
        onMain(() -> {
            if (host != null && !host.isDestroyed()) host.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) prefs.edit().clear().commit();
        if (prefsBefore != null) {
            for (Map.Entry<String, ?> e : prefsBefore.entrySet()) {
                Object v = e.getValue();
                if (v instanceof Boolean) prefs.edit().putBoolean(e.getKey(), (Boolean) v).apply();
                else if (v instanceof String) prefs.edit().putString(e.getKey(), (String) v).apply();
                else if (v instanceof Integer) prefs.edit().putInt(e.getKey(), (Integer) v).apply();
            }
            prefs.edit().commit();
        }
        deleteRecursive(testDir);
    }

    @Test
    public void stalePositionIsDroppedAndLongPressOpensMenu() throws Exception {
        MainFilesArrayAdapter adapter = paneAdapter();
        onMain(() -> adapter.restoreSelection(new HashSet<>(Arrays.asList(1, 2, 14))));
        assertEquals(new HashSet<>(Arrays.asList(1, 2)), adapter.selectedPositions);
        assertTrue(adapter.isMultiSelectMode());

        assertTrue("Row menu appears without crashing",
                longPressRowOpensMenu(1));
    }

    @Test
    public void onlyOutOfRangePositionsFallBackToSingleRowMenu() throws Exception {
        MainFilesArrayAdapter adapter = paneAdapter();
        onMain(() -> adapter.restoreSelection(new HashSet<>(Arrays.asList(14, 27))));
        assertTrue(adapter.selectedPositions.isEmpty());
        assertFalse(adapter.isMultiSelectMode());

        assertTrue("Single row menu still opens cleanly",
                longPressRowOpensMenu(1));
    }

    private MainFilesArrayAdapter paneAdapter() {
        RecyclerView rv = host.findViewById(R.id.listViewPane1);
        return (MainFilesArrayAdapter) rv.getAdapter();
    }

    private boolean longPressRowOpensMenu(int position) throws Exception {
        onMain(() -> {
            RecyclerView rv = host.findViewById(R.id.listViewPane1);
            rv.scrollToPosition(position);
        });
        instrumentation.waitForIdleSync();
        Boolean pressed = onMain(() -> {
            RecyclerView rv = host.findViewById(R.id.listViewPane1);
            for (int i = 0; i < rv.getChildCount(); i++) {
                View child = rv.getChildAt(i);
                RecyclerView.ViewHolder vh = rv.getChildViewHolder(child);
                if (vh instanceof MainFilesArrayAdapter.ViewHolder mv
                        && vh.getBindingAdapterPosition() == position
                        && mv.boundLongClickListener != null) {
                    return mv.boundLongClickListener.onLongClick(child);
                }
            }
            return false;
        });
        if (!Boolean.TRUE.equals(pressed)) return false;
        return pollMain(10_000, () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root.findViewById(R.id.fileMenuList) != null) return true;
            }
            return false;
        });
    }

    private <T> T onMain(Callable<T> callable) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) return callable.call();
        FutureTask<T> task = new FutureTask<>(callable);
        instrumentation.runOnMainSync(task);
        return task.get();
    }

    private void onMain(Runnable r) throws Exception {
        onMain(() -> {
            r.run();
            return null;
        });
    }

    private boolean pollMain(long timeoutMs, Callable<Boolean> cond) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (Boolean.TRUE.equals(onMain(cond))) return true;
            Thread.sleep(100);
        }
        return Boolean.TRUE.equals(onMain(cond));
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRecursive(k);
        f.delete();
    }
}
