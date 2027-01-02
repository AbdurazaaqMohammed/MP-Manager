package io.github.abdu.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Application;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.main.TouchDispatchRules;
import io.github.abdu.ui.files.MainFilesArrayAdapter;

/**
 * Contract tests for the two-pane interaction. Each test pins one observable
 * rule of {@link MainActivity#dispatchTouchEvent} and the multi-select
 * helpers, so a data-structure refactor of the pane state keeps the same
 * behavior.
 *
 * <p>Injection follows the existing instrumented tests: touches go through
 * {@code Activity.dispatchTouchEvent} at screen coordinates, and adapter
 * entry points are called on the main thread.</p>
 */
public class PaneInteractionContractInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Map<String, Object> originalPrefs = new HashMap<>();

    private Application application;
    private SharedPreferences preferences;
    private MainActivity main;
    private File folderA;
    private File folderB;

    @Before public void prepare() throws Exception {
        application = (Application) instrumentation.getTargetContext().getApplicationContext();
        preferences = PreferenceManager.getDefaultSharedPreferences(application);
        String[] keys = {"working_mode", "su_command", "startup_request_root", "root_file_ops",
                "icon_tap_toggles_selection", "pane_split_ratio", "last_path_1", "last_path_2"};
        for (String key : keys) originalPrefs.put(key, preferences.getAll().get(key));
        preferences.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putBoolean("icon_tap_toggles_selection", false)
                .putFloat("pane_split_ratio", 0.5f)
                .remove("last_path_1")
                .remove("last_path_2")
                .commit();
        executeShell(Build.VERSION.SDK_INT >= 30
                ? "appops set " + application.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow"
                : "pm grant " + application.getPackageName()
                        + " android.permission.WRITE_EXTERNAL_STORAGE");

        File root = new File(application.getCacheDir(), "pane-contract-" + System.nanoTime());
        folderA = new File(root, "alpha");
        folderB = new File(root, "beta");
        assertTrue(folderA.mkdirs());
        assertTrue(folderB.mkdirs());
        for (int i = 1; i <= 5; i++) {
            writeFile(new File(folderA, "a" + i + ".txt"));
            writeFile(new File(folderB, "b" + i + ".txt"));
        }

        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(application, MainActivity.class)
                        .putExtra("locatePath", folderA.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        assertTrue("MainActivity failed to launch", main != null);
        instrumentation.waitForIdleSync();
        awaitListed(1, "a1.txt");
        instrumentation.runOnMainSync(() -> {
            main.loadFolderInPane(folderB, false);
            main.paneStateOps.setSelectedPane(1);
        });
        instrumentation.waitForIdleSync();
        awaitListed(2, "b1.txt");
    }

    @After public void cleanup() {
        if (main != null) instrumentation.runOnMainSync(() -> main.finish());
        main = null;
        if (preferences != null) {
            SharedPreferences.Editor restore = preferences.edit();
            for (Map.Entry<String, Object> entry : originalPrefs.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if (value == null) restore.remove(key);
                else if (value instanceof Boolean) restore.putBoolean(key, (Boolean) value);
                else if (value instanceof String) restore.putString(key, (String) value);
                else if (value instanceof Float) restore.putFloat(key, (Float) value);
            }
            restore.commit();
        }
        deleteRecursively(folderA == null ? null : folderA.getParentFile());
    }

    private void executeShell(String command) {
        try (ParcelFileDescriptor.AutoCloseInputStream stream = new ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.getUiAutomation().executeShellCommand(command))) {
            byte[] buffer = new byte[256];
            while (stream.read(buffer) != -1) { /* wait for the shell command */ }
        } catch (Exception ignored) {
            // The fixture folders are app-private; the grant only keeps the
            // app's storage-permission screen from covering the activity.
        }
    }

    private static void writeFile(File file) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(new byte[]{1});
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        file.delete();
    }

    private void await(String message, Callable<Boolean> condition) throws Exception {
        long deadline = System.currentTimeMillis() + 30000;
        while (System.currentTimeMillis() < deadline) {
            AtomicReference<Boolean> result = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                try {
                    result.set(Boolean.TRUE.equals(condition.call()));
                } catch (Throwable ignored) {
                    result.set(false);
                }
            });
            if (Boolean.TRUE.equals(result.get())) return;
            Thread.sleep(50);
        }
        fail(message);
    }

    private void awaitListed(int pane, String firstName) throws Exception {
        await("pane " + pane + " must list the fixture folder " + firstName, () -> {
            RecyclerView list = paneView(pane);
            if (!(list.getAdapter() instanceof MainFilesArrayAdapter listed)) return false;
            for (Object value : listed.values) {
                if (value instanceof File file && firstName.equals(file.getName())) return true;
            }
            return false;
        });
    }

    private RecyclerView paneView(int pane) {
        return main.findViewById(pane == 1 ? R.id.listViewPane1 : R.id.listViewPane2);
    }

    private MainFilesArrayAdapter adapter(int pane) {
        RecyclerView.Adapter candidate = paneView(pane).getAdapter();
        assertTrue("pane " + pane + " must expose a file adapter, found " + candidate,
                candidate instanceof MainFilesArrayAdapter);
        return (MainFilesArrayAdapter) candidate;
    }

    private static Rect screenBounds(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1],
                location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    /** A visible file row in the pane, away from position 0 (the parent entry). */
    private Rect rowBounds(int pane, int position) throws Exception {
        AtomicReference<Rect> bounds = new AtomicReference<>();
        await("pane " + pane + " row " + position + " must be visible", () -> {
            RecyclerView.ViewHolder holder = paneView(pane).findViewHolderForAdapterPosition(position);
            if (holder == null || holder.itemView.getWidth() <= 0) return false;
            Rect rect = screenBounds(holder.itemView);
            bounds.set(rect);
            return rect.width() > 0 && rect.height() > 0;
        });
        return bounds.get();
    }

    private int edgeGuardPx() {
        return TouchDispatchRules.defaultInstance.edgeGuardPx(
                main.getResources().getDisplayMetrics().density);
    }

    private void dispatchTouch(long downTime, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0);
        try { main.dispatchTouchEvent(event); }
        finally { event.recycle(); }
    }

    /** Press and release inside the pane at the given screen point. */
    private boolean selectionExitVisible() {
        String exit = main.getString(R.string.selection_action_exit);
        android.view.ViewGroup bar = main.findViewById(R.id.bottomBar);
        if (bar == null) return false;
        for (int i = 0; i < bar.getChildCount(); i++) {
            View child = bar.getChildAt(i);
            if (child.getVisibility() == View.VISIBLE
                    && exit.contentEquals(child.getContentDescription() == null
                    ? "" : child.getContentDescription())) return true;
        }
        return false;
    }

    private void selectLastPane(int pane) {
        instrumentation.runOnMainSync(() -> main.paneStateOps.setCurrentPane(3 - pane));
        assertEquals("fixture: the other pane must be selected first", 3 - pane, main.lastPaneSelected);
    }

    @Test public void interiorTouchSelectsPaneOnDown() throws Exception {
        for (int pane : new int[]{1, 2}) {
            selectLastPane(pane);
            Rect row = rowBounds(pane, 2);
            float x = row.exactCenterX();
            float y = row.exactCenterY();
            assertTrue("fixture: tap must lie more than 32dp from the screen edge",
                    TouchDispatchRules.defaultInstance.isInteriorX(x, edgeGuardPx(),
                            main.getResources().getDisplayMetrics().widthPixels));
            long down = SystemClock.uptimeMillis();
            instrumentation.runOnMainSync(() -> dispatchTouch(down, MotionEvent.ACTION_DOWN, x, y));
            assertEquals("An interior touch (more than 32dp from the screen edge) on an inactive pane selects that pane",
                    pane, main.lastPaneSelected);
            instrumentation.runOnMainSync(() -> {
                // A vertical move keeps the press from opening a file on UP.
                dispatchTouch(down, MotionEvent.ACTION_MOVE, x, y + 100);
                dispatchTouch(down, MotionEvent.ACTION_CANCEL, x, y + 100);
            });
            instrumentation.waitForIdleSync();
        }
    }

    @Test public void edgeTouchSelectsPaneOnlyOnUp() throws Exception {
        int screenWidth = main.getResources().getDisplayMetrics().widthPixels;
        int guard = edgeGuardPx();
        for (int pane : new int[]{1, 2}) {
            selectLastPane(pane);
            Rect list = screenBounds(paneView(pane));
            // The bezel band: left 32dp of the screen for pane 1, right 32dp for pane 2.
            float x = pane == 1 ? (guard - 1f) / 2f : screenWidth - (guard - 1f) / 2f;
            assertTrue("fixture: pane " + pane + " must reach the screen edge bezel (bounds " + list
                    + ", x=" + x + ")", list.left <= x && x < list.right);
            Rect row = rowBounds(pane, 2);
            float y = row.exactCenterY();
            assertFalse("fixture: x must lie in the 32dp edge band",
                    TouchDispatchRules.defaultInstance.isInteriorX(x, guard, screenWidth));
            long down = SystemClock.uptimeMillis();
            instrumentation.runOnMainSync(() -> dispatchTouch(down, MotionEvent.ACTION_DOWN, x, y));
            assertEquals("A touch that starts inside the 32dp screen edge band must not change the selected pane on ACTION_DOWN",
                    3 - pane, main.lastPaneSelected);
            instrumentation.runOnMainSync(() -> dispatchTouch(down, MotionEvent.ACTION_UP, x, y));
            assertEquals("The pane becomes selected only after ACTION_UP of the same gesture",
                    pane, main.lastPaneSelected);
            instrumentation.waitForIdleSync();
        }
    }

    @Test public void swipeOnInactivePaneSelectsRowAndPane() throws Exception {
        selectLastPane(2);
        assertFalse(adapter(2).isMultiSelectMode());
        Rect row = rowBounds(2, 2);
        float start = row.left + row.width() * 0.15f;
        float end = row.left + row.width() * 0.85f;
        long down = SystemClock.uptimeMillis();
        for (int step = 0; step <= 16; step++) {
            int action = step == 0 ? MotionEvent.ACTION_DOWN
                    : step == 16 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
            float x = start + (end - start) * step / 16f;
            instrumentation.runOnMainSync(() -> dispatchTouch(down, action, x, row.exactCenterY()));
            SystemClock.sleep(12);
        }
        await("A vertical swipe on a row of the inactive pane must enter multi-select on that pane",
                () -> adapter(2).isMultiSelectMode() && adapter(2).selectedPositions.contains(2));
        assertEquals("A swipe on the inactive pane must also select that pane",
                2, main.lastPaneSelected);
        await("The multi-select bar must be visible after the swipe",
                this::selectionExitVisible);
    }

    @Test public void secondSwipeSelectsClosedRange() throws Exception {
        MainFilesArrayAdapter adapter = adapter(1);
        instrumentation.runOnMainSync(() -> adapter.handleSwipe(2));
        await("first swipe must select its row", () -> adapter.selectedPositions.contains(2));
        instrumentation.runOnMainSync(() -> adapter.handleSwipe(4));
        await("second swipe must extend the selection", () -> adapter.selectedPositions.size() >= 2);
        for (int position = 2; position <= 4; position++) {
            assertTrue("A second swipe on another row must select every position in the closed range [min, max]: "
                    + position + " missing from " + adapter.selectedPositions,
                    adapter.selectedPositions.contains(position));
        }
        assertEquals("The closed range [min, max] must hold no extra positions", 3,
                adapter.selectedPositions.size());
    }

    @Test public void tapDeselectsAndEmptySelectionExits() throws Exception {
        MainFilesArrayAdapter adapter = adapter(1);
        instrumentation.runOnMainSync(() -> adapter.handleSwipe(2));
        instrumentation.runOnMainSync(() -> adapter.handleSwipe(4));
        // The second swipe in multi-select mode selects the closed range 2..4.
        await("three rows must be selected", () -> adapter.selectedPositions.size() == 3);
        await("selection bar must be visible", this::selectionExitVisible);

        instrumentation.runOnMainSync(() -> adapter.handleMultiSelect(4));
        assertFalse("handleMultiSelect on a selected position must remove that position from the selection",
                adapter.selectedPositions.contains(4));
        assertTrue("The other selected positions must stay selected",
                adapter.selectedPositions.contains(2) && adapter.selectedPositions.contains(3));
        assertTrue("Selection must stay active while one row remains", adapter.isMultiSelectMode());

        instrumentation.runOnMainSync(() -> adapter.handleMultiSelect(3));
        assertTrue("Selection must stay active while one row remains", adapter.isMultiSelectMode());
        instrumentation.runOnMainSync(() -> adapter.handleMultiSelect(2));
        assertTrue("handleMultiSelect on the last selected position must empty the selection",
                adapter.selectedPositions.isEmpty());
        assertFalse("An empty selection must exit multi-select mode", adapter.isMultiSelectMode());
        await("An empty selection must hide the multi-select bar", () -> !selectionExitVisible());
    }

    @Test public void bothPanesMultiSelectAndExitAllLeavesBoth() throws Exception {
        MainFilesArrayAdapter first = adapter(1);
        MainFilesArrayAdapter second = adapter(2);
        instrumentation.runOnMainSync(() -> first.handleSwipe(2));
        instrumentation.runOnMainSync(() -> second.handleSwipe(2));
        await("both panes must be in multi-select at the same time",
                () -> first.isMultiSelectMode() && second.isMultiSelectMode());
        assertTrue(first.selectedPositions.contains(2));
        assertTrue(second.selectedPositions.contains(2));
        await("selection bar must be visible", this::selectionExitVisible);

        instrumentation.runOnMainSync(() -> main.multiSelect.exitAll());
        assertFalse("EXIT must leave multi-select on pane 1", first.isMultiSelectMode());
        assertFalse("EXIT must leave multi-select on pane 2", second.isMultiSelectMode());
        assertTrue(first.selectedPositions.isEmpty());
        assertTrue(second.selectedPositions.isEmpty());
        await("selection bar must hide after EXIT", () -> !selectionExitVisible());
    }

    @Test public void swapPaneFoldersKeepsAdaptersAndSelection() throws Exception {
        File folder1 = main.pane1Folder();
        File folder2 = main.pane2Folder();
        RecyclerView.Adapter adapter1 = paneView(1).getAdapter();
        RecyclerView.Adapter adapter2 = paneView(2).getAdapter();
        assertNotSame("fixture: panes must show different folders", folder1, folder2);
        assertNotSame("fixture: panes must use different adapters", adapter1, adapter2);
        int selected = main.lastPaneSelected;
        instrumentation.runOnMainSync(() -> main.paneStateOps.setCurrentPane(selected));
        assertEquals("fixture: recorded pane must be the selected one", selected, main.lastPaneSelected);

        instrumentation.runOnMainSync(() -> main.swapPaneFolders());
        assertEquals("swapPaneFolders must move the pane 1 folder to pane 2", folder1, main.pane2Folder());
        assertEquals("swapPaneFolders must move the pane 2 folder to pane 1", folder2, main.pane1Folder());
        assertSame("swapPaneFolders must keep the pane 1 adapter object", adapter1, paneView(1).getAdapter());
        assertSame("swapPaneFolders must keep the pane 2 adapter object", adapter2, paneView(2).getAdapter());
        assertEquals("swapPaneFolders must keep the selected pane", selected, main.lastPaneSelected);
        instrumentation.waitForIdleSync();

        // The sidebar action reloads both panes after the swap; mirror it.
        AtomicReference<Integer> generation = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            main.loadFolderInPaneAsync(main.paneFolder(true), true, false, () -> generation.set(1));
            main.loadFolderInPaneAsync(main.paneFolder(false), false, false, () -> generation.set(2));
        });
        await("both panes must finish reloading after the swap", () -> generation.get() != null
                && generation.get() == 2);
        assertEquals("reloaded pane 1 must show the swapped folder", folder2, main.pane1Folder());
        assertEquals("reloaded pane 2 must show the swapped folder", folder1, main.pane2Folder());
        assertEquals("the reload after the swap must keep the selected pane", selected, main.lastPaneSelected);
        for (Object value : adapter(1).values) {
            if (value instanceof File file && file.isFile()) {
                assertTrue("pane 1 must list files of " + folder2.getName(), file.getName().startsWith("b"));
                break;
            }
        }
        for (Object value : adapter(2).values) {
            if (value instanceof File file && file.isFile()) {
                assertTrue("pane 2 must list files of " + folder1.getName(), file.getName().startsWith("a"));
                break;
            }
        }
    }

    @Test public void lastPathKeysStayStable() {
        assertEquals("The last path of pane 1 must be stored under the key last_path_1",
                folderA.getAbsolutePath(), preferences.getString("last_path_1", null));
        assertEquals("The last path of pane 2 must be stored under the key last_path_2",
                folderB.getAbsolutePath(), preferences.getString("last_path_2", null));
    }
}
