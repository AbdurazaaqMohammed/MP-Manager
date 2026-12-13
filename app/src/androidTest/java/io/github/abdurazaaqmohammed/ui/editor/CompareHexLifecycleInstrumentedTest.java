package io.github.abdurazaaqmohammed.ui.editor;

import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ProgressBar;

import androidx.appcompat.widget.PopupMenu;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Destroying the comparator while a large comparison is still running must
 * dismiss its progress controller: a surviving instance stays registered in
 * ProgressManager's static live-instance list (and its ticker keeps the
 * destroyed activity alive).
 */
public class CompareHexLifecycleInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private CompareHexActivity activity;
    private File left;
    private File right;

    @After
    public void cleanup() {
        if (activity != null) {
            try {
                instrumentation.runOnMainSync(() -> {
                    if (!activity.isFinishing()) activity.finish();
                });
            } catch (Exception ignored) {
            }
            activity = null;
        }
        if (left != null) {
            //noinspection ResultOfMethodCallIgnored
            left.delete();
            left = null;
        }
        if (right != null) {
            //noinspection ResultOfMethodCallIgnored
            right.delete();
            right = null;
        }
    }

    @Test
    public void destroyingActivityDismissesProgressController() throws Exception {
        // Sparse files: the comparison stays busy scanning hundreds of
        // megabytes while the test destroys the activity underneath it.
        long size = 512L * 1024 * 1024;
        left = File.createTempFile("hex-left-", ".bin", instrumentation.getTargetContext().getCacheDir());
        right = File.createTempFile("hex-right-", ".bin", instrumentation.getTargetContext().getCacheDir());
        try (RandomAccessFile a = new RandomAccessFile(left, "rw");
             RandomAccessFile b = new RandomAccessFile(right, "rw")) {
            a.setLength(size);
            b.setLength(size);
            b.seek(0);
            b.write(0xFF);
        }

        activity = (CompareHexActivity) instrumentation.startActivitySync(new Intent(
                instrumentation.getTargetContext(), CompareHexActivity.class)
                .putExtra("file1", left.getAbsolutePath())
                .putExtra("file2", right.getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));

        instrumentation.runOnMainSync(() -> {
            assertTrue("comparison completed before lifecycle check", !ProgressManager.getLiveTasks().isEmpty());
            activity.finish();
        });

        long deadline = System.currentTimeMillis() + 30000;
        boolean destroyed = false;
        boolean progressReleased = false;
        while (System.currentTimeMillis() < deadline) {
            destroyed = activity.isDestroyed();
            progressReleased = ProgressManager.getLiveTasks().isEmpty();
            if (destroyed && progressReleased) break;
            Thread.sleep(100);
        }
        assertTrue("activity was not destroyed", destroyed);
        assertTrue("progress controller survived activity destruction",
                ProgressManager.getLiveTasks().isEmpty());
    }

    @Test
    public void recreationRestoresDifferencesOnlyFilterAndScroll() throws Exception {
        // 4096 bytes = 512 rows; the changed band at bytes 800..2399 spans
        // diff rows 100..299, i.e. 200 rows in the filtered list.
        byte[] leftBytes = new byte[4096];
        for (int i = 0; i < leftBytes.length; i++) leftBytes[i] = (byte) (i & 0xFF);
        byte[] rightBytes = leftBytes.clone();
        for (int i = 800; i <= 2399; i++) rightBytes[i] = (byte) (rightBytes[i] ^ 0xFF);

        left = File.createTempFile("hex-cmp-left-", ".bin",
                instrumentation.getTargetContext().getCacheDir());
        right = File.createTempFile("hex-cmp-right-", ".bin",
                instrumentation.getTargetContext().getCacheDir());
        try (FileOutputStream out = new FileOutputStream(left)) {
            out.write(leftBytes);
        }
        try (FileOutputStream out = new FileOutputStream(right)) {
            out.write(rightBytes);
        }

        activity = (CompareHexActivity) instrumentation.startActivitySync(new Intent(
                instrumentation.getTargetContext(), CompareHexActivity.class)
                .putExtra("file1", left.getAbsolutePath())
                .putExtra("file2", right.getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));

        awaitOnMain("comparison was not installed", 30000,
                () -> adapterItemCount() == 512 && fieldValue("result") != null);

        dispatchMenuAction(R.id.action_hex_diff_only);
        awaitOnMain("differences-only filter was not applied", 30000,
                () -> adapterItemCount() == 200);

        instrumentation.runOnMainSync(
                () -> layoutManager().scrollToPositionWithOffset(150, -20));
        awaitOnMain("scroll did not reach filtered row 150", 30000,
                () -> layoutManager().findFirstVisibleItemPosition() == 150);

        // Capture the expected pixel offset in the same main-thread block
        // that saves state, so no layout pass can intervene between the
        // two reads.
        Bundle bundle = new Bundle();
        int[] expectedOffset = {0};
        instrumentation.runOnMainSync(() -> {
            RecyclerView list = activity.findViewById(R.id.hex_diff_list);
            View firstChild = layoutManager().getChildAt(0);
            expectedOffset[0] = firstChild == null ? 0
                    : firstChild.getTop() - list.getPaddingTop();
            activity.onSaveInstanceState(bundle);
        });
        assertTrue("saved bundle lost the differences-only flag",
                bundle.getBoolean("hexcmp_diff_only", false));
        assertEquals("saved bundle lost the scroll position",
                150, bundle.getInt("hexcmp_scroll_pos", -1));
        assertEquals("saved bundle scroll offset",
                expectedOffset[0], bundle.getInt("hexcmp_scroll_offset", Integer.MIN_VALUE));

        recreateActivity();

        awaitOnMain("recreated activity did not reinstall the filtered list", 30000,
                () -> adapterItemCount() == 200);
        awaitOnMain("recreated activity did not restore scroll row 150", 10000,
                () -> layoutManager().findFirstVisibleItemPosition() == 150);

        boolean[] restored = new boolean[1];
        int[] progressVisibility = {View.VISIBLE};
        instrumentation.runOnMainSync(() -> {
            restored[0] = (Boolean) fieldValue("differencesOnly");
            progressVisibility[0] = ((ProgressBar) fieldValue("progressBar")).getVisibility();
        });
        assertTrue("differences-only filter was not restored", restored[0]);
        assertTrue("rebuilt menu does not show the restored filter check",
                menuItemChecked(R.id.action_hex_diff_only));
        assertEquals("progress bar still visible after recreation",
                View.GONE, progressVisibility[0]);

        dispatchMenuAction(R.id.action_hex_diff_only);
        awaitOnMain("filter did not clear after recreation", 30000,
                () -> adapterItemCount() == 512);
    }

    // Must run on the main thread.
    private Object fieldValue(String name) {
        try {
            Field field = CompareHexActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(activity);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    // Must run on the main thread.
    private LinearLayoutManager layoutManager() {
        return (LinearLayoutManager) fieldValue("layoutManager");
    }

    // Must run on the main thread.
    private int adapterItemCount() {
        Object adapter = fieldValue("adapter");
        return adapter == null ? -1 : ((RecyclerView.Adapter<?>) adapter).getItemCount();
    }

    private void awaitOnMain(String message, long timeoutMs, Supplier<Boolean> condition)
            throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (true) {
            boolean[] result = {false};
            instrumentation.runOnMainSync(() -> result[0] = condition.get());
            if (result[0]) return;
            if (System.currentTimeMillis() >= deadline) fail(message);
            Thread.sleep(100);
        }
    }

    // Must run on the main thread.
    private Menu buildMenu() {
        View toolbar = activity.findViewById(R.id.compare_hex_toolbar);
        Menu menu = new PopupMenu(activity, toolbar).getMenu();
        activity.onCreateOptionsMenu(menu);
        activity.onPrepareOptionsMenu(menu);
        return menu;
    }

    private void dispatchMenuAction(int itemId) {
        instrumentation.runOnMainSync(() -> {
            MenuItem item = buildMenu().findItem(itemId);
            assertNotNull("menu item missing: " + itemId, item);
            activity.onOptionsItemSelected(item);
        });
    }

    private boolean menuItemChecked(int itemId) {
        boolean[] checked = {false};
        instrumentation.runOnMainSync(() -> {
            MenuItem item = buildMenu().findItem(itemId);
            assertNotNull("menu item missing: " + itemId, item);
            checked[0] = item.isChecked();
        });
        return checked[0];
    }

    private void recreateActivity() {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                CompareHexActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> activity.recreate());
        CompareHexActivity recreated = (CompareHexActivity)
                monitor.waitForActivityWithTimeout(15000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("recreated activity was not launched", recreated);
        activity = recreated;
        instrumentation.waitForIdleSync();
    }
}
