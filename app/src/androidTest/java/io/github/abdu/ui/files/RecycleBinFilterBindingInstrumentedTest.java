package io.github.abdu.ui.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.EditText;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.util.io.RecycleBin;
import io.github.abdu.ui.files.RecycleBinActivity;
import io.github.abdu.ui.files.RecycleBinDialog;

/** Proves real filter input updates both recycle-bin adapters through domain rules. */
@SdkSuppress(minSdkVersion = 29)
public class RecycleBinFilterBindingInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fixtureDir;
    private Activity host;

    @Before
    public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getCacheDir(),
                "recycle-filter-" + System.currentTimeMillis());
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        File binDir = new File(fixtureDir, "bin");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("recycle_bin_dir", binDir.getAbsolutePath())
                .putString("recycle_bin_mode", RecycleBin.MODE_NEVER)
                .putBoolean("recycle_bin_last", false).commit()));
    }

    @After
    public void tearDown() throws Exception {
        if (host != null && !host.isFinishing()) {
            instrumentation.runOnMainSync(() -> host.finish());
        }
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            RecycleBin.emptyBin(context);
            restore(prefs, prefsBefore);
        });
        deleteQuietly(fixtureDir);
    }

    @Test
    public void dialogFilterInputUpdatesAdapter() throws Exception {
        MainActivity main = launchMain();
        seedThreeItems();
        instrumentation.runOnMainSync(() ->
                RecycleBinDialog.show(main, null, null));
        View root = pollDialogRoot();
        assertNotNull("RecycleBinDialog window shown", root);
        pollItemCount(root, 3, "Dialog initially shows three bin items");

        setSearchText(root, "ALPHA_ITEM");
        pollItemCount(root, 1, "Dialog filter input narrows adapter to alpha");

        instrumentation.runOnMainSync(() -> {
            Button closeButton = null;
            for (Button button : all(root, Button.class)) {
                if (main.getString(R.string.close).contentEquals(button.getText())) {
                    closeButton = button;
                    break;
                }
            }
            assertNotNull("Close button present", closeButton);
            assertTrue("Close button clicked", closeButton.performClick());
        });
        awaitDetached(root);
    }

    @Test
    public void activityFilterInputUpdatesAdapter() throws Exception {
        seedThreeItems();
        Activity activity = instrumentation.startActivitySync(
                new Intent(context, RecycleBinActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        host = activity;
        View root = activity.getWindow().getDecorView();
        pollItemCount(root, 3, "Activity initially shows three bin items");

        setSearchText(root, "beta_item");
        pollItemCount(root, 1, "Activity filter input narrows adapter to beta");
    }

    private MainActivity launchMain() {
        MainActivity main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        host = main;
        instrumentation.waitForIdleSync();
        return main;
    }

    private void seedThreeItems() {
        String[] names = {"alpha_item.txt", "beta_item.log", "gamma_item.md"};
        instrumentation.runOnMainSync(() -> {
            for (String name : names) {
                try {
                    File source = new File(fixtureDir, name);
                    Files.write(source.toPath(), name.getBytes(StandardCharsets.UTF_8));
                    assertTrue("Moved to isolated bin: " + name, RecycleBin.moveToBin(context, source));
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            }
        });
        assertEquals(3, RecycleBin.entries(context).size());
    }

    private View pollDialogRoot() throws Exception {
        final View[] found = {null};
        pollUntil(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                View title = root.findViewById(R.id.recycleBinDialogTitle);
                if (title != null && root.isShown()) {
                    found[0] = root;
                    return true;
                }
            }
            return false;
        }, "RecycleBinDialog root visible");
        return found[0];
    }

    private void setSearchText(View root, String text) {
        instrumentation.runOnMainSync(() -> {
            List<EditText> inputs = all(root, EditText.class);
            assertFalse("Filter EditText present", inputs.isEmpty());
            inputs.get(0).setText(text);
        });
        instrumentation.waitForIdleSync();
    }

    private void pollItemCount(View root, int expected, String label) throws Exception {
        pollUntil(() -> itemCount(root) == expected, label + " (expected " + expected + ")");
    }

    private int itemCount(View root) {
        final int[] count = {-1};
        instrumentation.runOnMainSync(() -> {
            for (RecyclerView list : all(root, RecyclerView.class)) {
                if (list.getAdapter() != null) {
                    count[0] = list.getAdapter().getItemCount();
                    return;
                }
            }
        });
        return count[0];
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000L;
        while (SystemClock.uptimeMillis() < deadline) {
            final boolean[] attached = {false};
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(100L);
        }
        assertFalse("Dialog dismissed", root.isAttachedToWindow());
    }

    private void pollUntil(Check condition, String label) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000L;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.ok()) {
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(150L);
        }
        assertTrue(label, condition.ok());
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> out = new ArrayList<>();
        if (root == null) return out;
        if (type.isInstance(root)) out.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                out.addAll(all(group.getChildAt(i), type));
            }
        }
        return out;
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
                Set<String> strings = new java.util.HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }

    private static void deleteQuietly(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteQuietly(child);
        }
        file.delete();
    }

    private interface Check {
        boolean ok() throws Exception;
    }
}
