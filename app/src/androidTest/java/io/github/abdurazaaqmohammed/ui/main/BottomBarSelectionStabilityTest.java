package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.RotateDrawable;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SelectionBarItems;

/**
 * Regression coverage for primary bottom-bar stability through multi-select.
 *
 * <p>The bottom bar must keep the same slot bounds and horizontal scroll offset
 * while selection helpers replace navigation controls in the same row. Fixtures
 * are app-private, so no shared-storage browsing is needed; a test-only legacy
 * storage grant is made solely to keep the app's permission screen from covering
 * the activity on API 24.</p>
 */
public class BottomBarSelectionStabilityTest {

    private static final String SIX_BUTTONS =
            "nav:back|nav:forward|nav:add|nav:sync|nav:up|file:copy";
    private static final String SIX_BUTTONS_SELECTION =
            "sel:select_all|sel:invert|sel:exit|sel:same_type|sel:help|file:copy";
    private static final String SINGLE_FILE_SELECTION = "file:copy";
    private static final String FIVE_BUTTONS =
            "nav:back|nav:forward|nav:add|nav:sync|nav:up";
    private static final String REORDERED_NO_ADD =
            "file:rename|nav:up|file:copy|nav:sync|nav:back";
    private static final String TEN_BUTTONS =
            "nav:back|nav:forward|nav:add|nav:sync|nav:up"
                    + "|file:copy|file:move|file:rename|file:delete|file:share";
    private static final String TEN_BUTTONS_SELECTION =
            "sel:select_all|sel:invert|sel:exit|sel:same_type|sel:help"
                    + "|file:copy|file:move|file:rename|file:delete|file:share";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Map<String, Object> originalPrefs = new HashMap<>();

    private Application application;
    private SharedPreferences preferences;
    private String originalBar;
    private String originalSelectionBar;
    private MainActivity main;
    private MainFilesArrayAdapter adapter;
    private File folder;
    private String animatorScale;
    private boolean changedAnimatorScale;

    @Before public void prepare() throws Exception {
        application = (Application) instrumentation.getTargetContext().getApplicationContext();
        preferences = PreferenceManager.getDefaultSharedPreferences(application);
        originalBar = preferences.getString(BottomBarItemsPort.PREF_KEY, null);
        originalSelectionBar = preferences.getString(SelectionBarItems.PREF_KEY, null);

        String[] keys = {"working_mode", "su_command", "startup_request_root", "root_file_ops",
                "back_navigates_folders", "show_file_permissions", "icon_tap_toggles_selection", BottomBarItemsPort.V2_RESET_PROMPTED_KEY};
        for (String key : keys) originalPrefs.put(key, preferences.getAll().get(key));
        preferences.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putBoolean("back_navigates_folders", true)
                .putBoolean("show_file_permissions", false)
                .putBoolean("icon_tap_toggles_selection", false)
                .putBoolean(BottomBarItemsPort.V2_RESET_PROMPTED_KEY, true)
                .commit();
        grantStorageForLaunch();

        folder = new File(application.getFilesDir(),
                "bottom-bar-stability-" + System.nanoTime());
        assertTrue(folder.mkdirs());
        writeFile(new File(folder, "one.txt"));
        writeFile(new File(folder, "two.txt"));
        writeFile(new File(folder, "three.txt"));
    }

    @After public void cleanup() {
        if (main != null) instrumentation.runOnMainSync(() -> main.finish());
        if (changedAnimatorScale) {
            executeShell(animatorScale == null
                    ? "settings delete global animator_duration_scale"
                    : "settings put global animator_duration_scale " + animatorScale);
        }
        if (preferences != null) {
            SharedPreferences.Editor restore = preferences.edit();
            for (Map.Entry<String, Object> entry : originalPrefs.entrySet()) {
                Object value = entry.getValue();
                if (value == null) restore.remove(entry.getKey());
                else if (value instanceof Boolean) restore.putBoolean(entry.getKey(), (Boolean) value);
                else if (value instanceof String) restore.putString(entry.getKey(), (String) value);
            }
            if (originalBar == null) restore.remove(BottomBarItemsPort.PREF_KEY);
            else restore.putString(BottomBarItemsPort.PREF_KEY, originalBar);
            if (originalSelectionBar == null) restore.remove(SelectionBarItems.PREF_KEY);
            else restore.putString(SelectionBarItems.PREF_KEY, originalSelectionBar);
            restore.commit();
        }
        deleteRecursively(folder);
    }

    private void grantStorageForLaunch() {
        String command = Build.VERSION.SDK_INT >= 30
                ? "appops set " + application.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow"
                : "pm grant " + application.getPackageName()
                        + " android.permission.WRITE_EXTERNAL_STORAGE";
        executeShell(command);
    }

    private void executeShell(String command) {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[256];
            while (input.read(buffer) != -1) { /* wait for the shell command */ }
        } catch (Exception ignored) {
            // The fixture folder is app-private; the grant only prevents the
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
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        file.delete();
    }

    private void launchWith(String barConfig) throws Exception {
        launchWith(barConfig, SelectionBarItems.serialize(SelectionBarItems.defaults()));
    }

    /**
     * Selection buttons are stored independently from the primary bar, so every
     * fixture must configure both. The selection list accepts {@code sel:} and
     * {@code file:} entries only; custom fixtures mirror the normal slot count where the test
     * checks that layout does not move.
     */
    private void launchWith(String barConfig, String selectionConfig) throws Exception {
        SharedPreferences.Editor editor = preferences.edit()
                .putString(BottomBarItemsPort.PREF_KEY, barConfig);
        if (selectionConfig == null) editor.remove(SelectionBarItems.PREF_KEY);
        else editor.putString(SelectionBarItems.PREF_KEY, selectionConfig);
        editor.commit();
        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(application, MainActivity.class)
                        .putExtra("locatePath", folder.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        assertNotNull("MainActivity failed to launch", main);
        instrumentation.waitForIdleSync();
        // locatePath already loads pane 1 during Activity startup (see
        // MainActivity.onResume). A second load here races that async call and
        // can leave `adapter` pointing at a view the pane later replaces, so
        // selection entered on the captured instance is lost on pane return.
        instrumentation.runOnMainSync(() -> main.paneStateOps.setSelectedPane(1));
        instrumentation.waitForIdleSync();
        await("fixture folder must be listed", () -> {
            RecyclerView pane = main.findViewById(R.id.listViewPane1);
            if (!(pane.getAdapter() instanceof MainFilesArrayAdapter listed)) return false;
            for (Object value : listed.values) {
                if (value instanceof File file && "one.txt".equals(file.getName())) return true;
            }
            return false;
        });
        AtomicReference<MainFilesArrayAdapter> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            RecyclerView pane = main.findViewById(R.id.listViewPane1);
            ref.set(pane.getAdapter() instanceof MainFilesArrayAdapter listed ? listed : null);
        });
        adapter = ref.get();
        assertNotNull("pane 1 must expose a file adapter", adapter);
        assertTrue("fixture rows missing", adapter.values.length >= 4);
        await("primary bar must be laid out", () -> {
            LinearLayout bar = main.findViewById(R.id.bottomBar);
            if (bar == null || bar.getWidth() <= 0) return false;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View child = bar.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE && child.getWidth() <= 0) return false;
            }
            return true;
        });
        awaitLayoutSettled("primary bar layout did not settle");
    }

    private void await(String message, Callable<Boolean> condition) throws Exception {
        await(message, condition, 30000);
    }

    private void await(String message, Callable<Boolean> condition, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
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

    private void awaitLayoutSettled(String message) throws Exception {
        instrumentation.waitForIdleSync();
        await(message, () -> {
            LinearLayout bar = main.findViewById(R.id.bottomBar);
            View scroll = main.findViewById(R.id.bottomBarScroll);
            if (bar == null || scroll == null || bar.isLayoutRequested() || scroll.isLayoutRequested()) {
                return false;
            }
            if (bar.isInLayout() || scroll.isInLayout()) return false;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View child = bar.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE
                        && (child.isLayoutRequested() || child.isInLayout())) {
                    return false;
                }
            }
            return true;
        });
        instrumentation.waitForIdleSync();
    }

    private Snapshot snapshot() {
        AtomicReference<Snapshot> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            LinearLayout bar = main.findViewById(R.id.bottomBar);
            HorizontalScrollView scroll = main.findViewById(R.id.bottomBarScroll);
            List<Rect> bounds = new ArrayList<>();
            List<String> descriptions = new ArrayList<>();
            if (bar != null) {
                for (int i = 0; i < bar.getChildCount(); i++) {
                    View child = bar.getChildAt(i);
                    if (child.getVisibility() != View.VISIBLE) continue;
                    int[] location = new int[2];
                    child.getLocationOnScreen(location);
                    Rect rect = new Rect(location[0], location[1],
                            location[0] + child.getWidth(), location[1] + child.getHeight());
                    assertTrue("primary button has not been laid out",
                            rect.width() > 0 && rect.height() > 0);
                    bounds.add(rect);
                    descriptions.add(String.valueOf(child.getContentDescription()));
                }
            }
            ref.set(new Snapshot(bounds, scroll == null ? -1 : scroll.getScrollX(),
                    screenBounds(scroll), screenBounds(main.findViewById(R.id.listViewPane1)),
                    descriptions));
        });
        assertNotNull("snapshot must run on the main thread", ref.get());
        return ref.get();
    }

    private void assertStable(String phase, Snapshot expected, int expectedVisibleButtons) throws Exception {
        awaitLayoutSettled(phase + ": layout did not settle");
        Snapshot actual = snapshot();
        assertEquals(phase + ": bottom-bar scrollX changed", expected.scrollX(), actual.scrollX());
        assertEquals(phase + ": visible primary button count changed",
                expectedVisibleButtons, actual.bounds().size());
        assertEquals(phase + ": primary button bounds/order changed", expected.bounds(), actual.bounds());
        assertEquals(phase + ": bottom bar moved or gained another row", expected.bar(), actual.bar());
        assertEquals(phase + ": file pane resized for selection controls", expected.pane(), actual.pane());
        if (phase.equals("exit selection") || phase.equals("binder refresh")) {
            assertEquals(phase + ": configured button actions/order were not restored",
                    expected.descriptions(), actual.descriptions());
        }
    }

    private static Rect screenBounds(View view) {
        assertNotNull(view);
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1],
                location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    private View selectionExit() {
        LinearLayout bar = main.findViewById(R.id.bottomBar);
        String exit = main.getString(R.string.selection_action_exit);
        for (int i = 0; i < bar.getChildCount(); i++) {
            View child = bar.getChildAt(i);
            if (child.getVisibility() == View.VISIBLE
                    && exit.contentEquals(child.getContentDescription() == null
                    ? "" : child.getContentDescription())) return child;
        }
        return null;
    }

    private void startSelection() throws Exception {
        instrumentation.runOnMainSync(() -> adapter.handleSwipe(1));
        await("selection helpers should become visible", () -> adapter.isMultiSelectMode()
                && selectionExit() != null);
    }

    private void startSelectionBySwipe() throws Exception {
        AtomicReference<Rect> rowBounds = new AtomicReference<>();
        await("first file row must be visible for swipe", () -> {
            RecyclerView pane = main.findViewById(R.id.listViewPane1);
            RecyclerView.ViewHolder holder = pane.findViewHolderForAdapterPosition(1);
            if (holder == null) return false;
            rowBounds.set(screenBounds(holder.itemView));
            return rowBounds.get().width() > 0;
        });
        Rect row = rowBounds.get();
        float start = row.left + row.width() * 0.15f;
        float end = row.left + row.width() * 0.85f;
        long down = SystemClock.uptimeMillis();
        for (int step = 0; step <= 16; step++) {
            int action = step == 0 ? MotionEvent.ACTION_DOWN
                    : step == 16 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
            MotionEvent event = MotionEvent.obtain(down, down + step * 12L,
                    action, start + (end - start) * step / 16f, row.exactCenterY(), 0);
            instrumentation.runOnMainSync(() -> {
                View decor = main.getWindow().getDecorView();
                int[] origin = new int[2];
                decor.getLocationOnScreen(origin);
                event.offsetLocation(-origin[0], -origin[1]);
                decor.dispatchTouchEvent(event);
            });
            event.recycle();
            SystemClock.sleep(12);
        }
        await("swiping a file should show selection controls in the bottom bar",
                () -> adapter.isMultiSelectMode() && selectionExit() != null);
    }

    private void tapRowChild(int position, int childId) throws Exception {
        // Sample the holder and dispatch in one main-thread pass: selection
        // changes rebind rows async, so reading bounds in an earlier pass
        // races the layout pass that follows notifyDataSetChanged.
        // Pointer injection (sendPointerSync / UiAutomation) does not reach
        // the rows on this AVD - the baseline swipe-by-pointer test fails
        // the same way - so dispatch at the decor view, which applies the
        // same hierarchy transforms as real input.
        for (int attempt = 0; attempt < 20; attempt++) {
            AtomicReference<Boolean> dispatched = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                RecyclerView pane = main.findViewById(R.id.listViewPane1);
                RecyclerView.ViewHolder holder = pane.findViewHolderForAdapterPosition(position);
                if (holder == null) return;
                View child = holder.itemView.findViewById(childId);
                if (child == null || child.getWidth() <= 0 || !child.isAttachedToWindow()) return;
                Rect rect = screenBounds(child);
                float x = rect.exactCenterX();
                float y = rect.exactCenterY();
                long down = SystemClock.uptimeMillis();
                MotionEvent downEvent = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0);
                MotionEvent upEvent = MotionEvent.obtain(down, down + 60, MotionEvent.ACTION_UP, x, y, 0);
                View decor = main.getWindow().getDecorView();
                decor.dispatchTouchEvent(downEvent);
                decor.dispatchTouchEvent(upEvent);
                downEvent.recycle();
                upEvent.recycle();
                dispatched.set(true);
            });
            if (Boolean.TRUE.equals(dispatched.get())) {
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(100);
        }
        fail("row child never became tappable at position " + position);
    }

    /** Taps until the expected state lands; a tap lost to a row rebind is a no-op. */
    private void tapUntil(int position, int childId, String message, Callable<Boolean> condition)
            throws Exception {
        long deadline = System.currentTimeMillis() + 30000;
        while (System.currentTimeMillis() < deadline) {
            tapRowChild(position, childId);
            try {
                await(message, condition, 3000);
                return;
            } catch (AssertionError missed) {
                // Tap was lost while rows rebound after the previous tap; retry.
            }
        }
        fail(message);
    }

    private Activity tapRowChildOpensEditor(int position, int childId) throws Exception {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                "io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity", null, false);
        try {
            Activity activity = null;
            for (int attempt = 0; attempt < 6 && activity == null; attempt++) {
                tapRowChild(position, childId);
                activity = instrumentation.waitForMonitorWithTimeout(monitor, 8000);
            }
            assertNotNull("tapping a text file row should open the text editor", activity);
            return activity;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private void addSecondSelection() throws Exception {
        instrumentation.runOnMainSync(() -> adapter.handleMultiSelect(2));
        await("second row should be selected", () -> adapter.selectedPositions.size() == 2);
    }

    private void exitSelection() throws Exception {
        instrumentation.runOnMainSync(() -> {
            View exit = selectionExit();
            assertNotNull(exit);
            exit.performClick();
        });
        await("selection helpers should hide", () -> !adapter.isMultiSelectMode()
                && selectionExit() == null);
    }

    private void switchPaneAndBack() throws Exception {
        instrumentation.runOnMainSync(() -> {
            main.paneStateOps.setSelectedPane(2);
            main.multiSelect.onPaneTouched(2);
        });
        await("selection helpers should hide on the other pane",
                () -> selectionExit() == null);
        instrumentation.runOnMainSync(() -> {
            main.paneStateOps.setSelectedPane(1);
            main.multiSelect.onPaneTouched(1);
        });
        await("selection helpers should return on the selected pane",
                () -> selectionExit() != null);
    }

    private void screenshot(String name) {
        try {
            File external = application.getExternalFilesDir(null);
            if (external == null) return;
            File directory = new File(external, "bottom-bar-stability");
            if (!directory.isDirectory() && !directory.mkdirs()) return;
            Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
            if (bitmap == null) return;
            File output = new File(directory, name + ".png");
            try (FileOutputStream stream = new FileOutputStream(output)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
            } finally {
                bitmap.recycle();
            }
            System.out.println("bottom-bar-stability screenshot: " + output.getAbsolutePath());
        } catch (Throwable t) {
            System.out.println("bottom-bar-stability screenshot skipped: " + name + " " + t);
        }
    }

    private int rotationLevel(View view) {
        assertTrue("Add/Exit should be an image", view instanceof ImageView);
        ImageView image = (ImageView) view;
        assertTrue("the icon drawable should animate without rotating the touch target",
                image.getDrawable() instanceof RotateDrawable);
        RotateDrawable drawable = (RotateDrawable) image.getDrawable();
        assertEquals(0f, drawable.getFromDegrees(), 0f);
        assertEquals(45f, drawable.getToDegrees(), 0f);
        assertEquals("the button's touch target must not rotate", 0f, image.getRotation(), 0f);
        return drawable.getLevel();
    }

    @Test public void addIconRotatesBothWaysWithoutMovingItsSlot() throws Exception {
        animatorScale = android.provider.Settings.Global.getString(application.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE);
        changedAnimatorScale = true;
        executeShell("settings put global animator_duration_scale 2");
        launchWith(FIVE_BUTTONS);
        Snapshot before = snapshot();
        startSelection();
        await("plus should visibly animate toward X", () -> {
            int level = rotationLevel(selectionExit());
            return level > 0 && level < 10000;
        });

        instrumentation.runOnMainSync(() -> {
            int level = rotationLevel(selectionExit());
            main.refreshBottomBar();
            assertEquals("refresh must keep the current animation progress",
                    level, rotationLevel(selectionExit()));
        });
        await("selection icon should finish its 45-degree rotation",
                () -> rotationLevel(selectionExit()) == 10000);
        assertStable("animated selection", before, 5);

        exitSelection();
        await("X should visibly animate back to plus", () -> {
            int level = rotationLevel(main.findViewById(R.id.addButton));
            return level > 0 && level < 10000;
        });
        await("Add should finish returning to zero degrees",
                () -> rotationLevel(main.findViewById(R.id.addButton)) == 0);
        assertStable("exit selection", before, 5);
    }

    @Test public void fiveButtonsKeepOneRowThroughSelection() throws Exception {
        launchWith(FIVE_BUTTONS);
        Snapshot before = snapshot();
        assertEquals(5, before.bounds().size());
        screenshot("five-normal");

        startSelectionBySwipe();
        assertStable("enter selection", before, 5);
        assertEquals("Exit must remain in the familiar Add slot",
                main.getString(R.string.selection_action_exit), snapshot().descriptions().get(2));
        screenshot("five-selected");

        instrumentation.runOnMainSync(main::refreshBottomBar);
        await("refresh must retain selection controls", () -> selectionExit() != null);
        assertStable("refresh during selection", before, 5);

        addSecondSelection();
        assertStable("change selection", before, 5);
        switchPaneAndBack();
        assertStable("pane switch", before, 5);

        instrumentation.runOnMainSync(() -> {
            LinearLayout bar = main.findViewById(R.id.bottomBar);
            String selectAll = main.getString(android.R.string.selectAll);
            View control = null;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View child = bar.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE
                        && selectAll.contentEquals(child.getContentDescription() == null
                        ? "" : child.getContentDescription())) control = child;
            }
            assertNotNull("select all should occupy a bottom-bar slot", control);
            assertTrue("selection control must stay enabled after a pane switch", control.isEnabled());
            assertTrue(control.performClick());
        });
        await("select all should select all three fixtures", () -> adapter.selectedPositions.size() == 3);
        assertStable("select all", before, 5);

        exitSelection();
        assertStable("exit selection", before, 5);
        screenshot("five-restored");
    }

    @Test public void iconTapTogglesSelectionWhenEnabled() throws Exception {
        preferences.edit().putBoolean("icon_tap_toggles_selection", true).commit();
        launchWith(FIVE_BUTTONS);

        tapUntil(1, R.id.fileIcon, "icon tap should enter selection mode with the tapped row",
                () -> adapter.isMultiSelectMode() && adapter.selectedPositions.contains(1));

        tapUntil(2, R.id.fileIcon, "a second icon tap should select a second row",
                () -> adapter.selectedPositions.size() == 2 && adapter.selectedPositions.contains(2));

        tapUntil(1, R.id.fileIcon, "tapping a selected icon should deselect only that row",
                () -> adapter.selectedPositions.size() == 1 && !adapter.selectedPositions.contains(1));

        tapUntil(2, R.id.fileName, "deselecting the last row should exit selection mode",
                () -> !adapter.isMultiSelectMode() && adapter.selectedPositions.isEmpty());

        Activity editor = tapRowChildOpensEditor(1, R.id.fileName);
        instrumentation.runOnMainSync(editor::finish);
    }

    @Test public void iconTapOpensFileWhenDisabled() throws Exception {
        launchWith(FIVE_BUTTONS);
        Activity editor = tapRowChildOpensEditor(1, R.id.fileIcon);
        instrumentation.runOnMainSync(editor::finish);
        assertTrue("disabled icon tap must not enter selection mode", !adapter.isMultiSelectMode());
    }

    @Test public void sixButtonCopyWithSelectionKeepsPrimaryBounds() throws Exception {
        launchWith(SIX_BUTTONS, SIX_BUTTONS_SELECTION);
        Snapshot before = snapshot();
        assertEquals(6, before.bounds().size());
        screenshot("six-normal");

        startSelection();
        assertStable("enter selection", before, 6);
        assertEquals("custom Copy action must remain in its configured slot",
                before.descriptions().get(5), snapshot().descriptions().get(5));
        screenshot("six-selected");

        addSecondSelection();
        assertStable("change selection", before, 6);

        switchPaneAndBack();
        assertStable("pane switch", before, 6);

        exitSelection();
        assertStable("exit selection", before, 6);
    }

    @Test public void reorderedConfigWithoutAddKeepsPrimaryBounds() throws Exception {
        launchWith(REORDERED_NO_ADD);
        Snapshot before = snapshot();
        assertEquals(5, before.bounds().size());

        startSelection();
        assertStable("enter selection", before, 5);

        addSecondSelection();
        assertStable("change selection", before, 5);

        exitSelection();
        assertStable("exit selection", before, 5);
    }

    @Test public void singleFileButtonKeepsItsSlotAndCanExitSelection() throws Exception {
        launchWith("file:copy", SINGLE_FILE_SELECTION);
        Snapshot before = snapshot();
        assertEquals(1, before.bounds().size());

        instrumentation.runOnMainSync(() -> adapter.handleSwipe(1));
        await("swipe should enter selection", adapter::isMultiSelectMode);
        assertStable("enter selection", before, 1);
        assertEquals("the only custom file action must remain available",
                before.descriptions(), snapshot().descriptions());
        addSecondSelection();
        assertStable("change selection", before, 1);
        instrumentation.runOnMainSync(main::onBackPressed);
        await("system back should exit selection", () -> !adapter.isMultiSelectMode());
        assertStable("exit selection", before, 1);
    }

    @Test public void shortSelectionBarShowsOnlyConfiguredSelectionActions() throws Exception {
        launchWith(FIVE_BUTTONS, "sel:exit|sel:select_all");
        Snapshot before = snapshot();
        assertEquals(5, before.bounds().size());

        startSelection();
        Snapshot selected = snapshot();
        assertEquals("only the two configured selection actions should be visible",
                2, selected.bounds().size());
        assertEquals(main.getString(R.string.selection_action_exit), selected.descriptions().get(0));
        assertEquals(main.getString(android.R.string.selectAll), selected.descriptions().get(1));
        assertEquals(before.bar(), selected.bar());
        assertEquals(before.pane(), selected.pane());
        assertEquals(before.scrollX(), selected.scrollX());

        exitSelection();
        assertStable("exit selection", before, 5);
    }

    @Test public void selectionBarBeyondFiveButtonsShowsAllConfiguredSelectionActions() throws Exception {
        launchWith(
                "nav:back|nav:forward|nav:add|nav:sync|nav:up|file:copy|file:move",
                "sel:select_all|sel:invert|sel:exit|sel:same_type|sel:help|file:delete|file:share");
        Snapshot before = snapshot();
        assertEquals(7, before.bounds().size());

        startSelection();
        Snapshot selected = snapshot();
        assertEquals("all 7 configured selection actions should be visible",
                7, selected.bounds().size());
        assertEquals(main.getString(R.string.delete), selected.descriptions().get(5));
        assertEquals(main.getString(R.string.share), selected.descriptions().get(6));

        exitSelection();
        assertStable("exit selection", before, 7);
    }

    @Test public void tenButtonScrolledBarKeepsPrimaryBoundsAndOffset() throws Exception {
        launchWith(TEN_BUTTONS, TEN_BUTTONS_SELECTION);
        instrumentation.runOnMainSync(() -> {
            HorizontalScrollView scroll = main.findViewById(R.id.bottomBarScroll);
            View content = scroll.getChildAt(0);
            int contentWidth = content == null ? 0 : content.getMeasuredWidth();
            int viewport = scroll.getWidth() - scroll.getPaddingLeft() - scroll.getPaddingRight();
            int maxScroll = Math.max(0, contentWidth - viewport);
            assertTrue("ten-button bar should be horizontally scrollable", maxScroll > 0);
            scroll.scrollTo(Math.max(1, Math.min(120, maxScroll / 2)), 0);
        });
        awaitLayoutSettled("scrolled bar layout did not settle");
        Snapshot scrolled = snapshot();
        assertEquals(10, scrolled.bounds().size());
        assertTrue("scroll offset should be non-zero", scrolled.scrollX() > 0);

        startSelection();
        assertStable("enter selection", scrolled, 10);
        assertEquals("custom file actions must remain available in their configured slots",
                scrolled.descriptions().subList(5, 10), snapshot().descriptions().subList(5, 10));
        screenshot("ten-scrolled-selected");

        // Binder refreshes are no longer skipped during selection; they must
        // still leave the primary row and offset untouched.
        instrumentation.runOnMainSync(main::refreshBottomBar);
        await("binder refresh during selection must preserve the offset", () -> {
            HorizontalScrollView scroll = main.findViewById(R.id.bottomBarScroll);
            return scroll.getScrollX() == scrolled.scrollX();
        });
        assertStable("binder refresh during selection", scrolled, 10);

        addSecondSelection();
        assertStable("change selection", scrolled, 10);

        exitSelection();
        assertStable("exit selection", scrolled, 10);

        // A later binder refresh (returning from settings, configuration, etc.)
        // must restore the same offset, not jump to the start.
        instrumentation.runOnMainSync(main::refreshBottomBar);
        await("binder refresh must preserve the horizontal offset", () -> {
            HorizontalScrollView scroll = main.findViewById(R.id.bottomBarScroll);
            return scroll.getScrollX() == scrolled.scrollX();
        });
        assertStable("binder refresh", scrolled, 10);
    }

    private record Snapshot(List<Rect> bounds, int scrollX, Rect bar, Rect pane,
                            List<String> descriptions) {}
}
