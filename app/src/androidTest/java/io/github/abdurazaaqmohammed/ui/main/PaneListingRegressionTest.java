package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.files.RightMenuAdapter;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import androidx.core.view.GravityCompat;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.io.File;
import java.io.FileFilter;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.RightMenuOrder;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile;

/** Exercises the pane with realistic ShizukuFile listing results, without requiring Shizuku. */
public class PaneListingRegressionTest {
    private static final String PANE_SPLIT_RATIO_KEY = "pane_split_ratio";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private MainActivity main;
    private File dir;
    private SharedPreferences preferences;
    private boolean hadPaneSplitRatio;
    private float originalPaneSplitRatio;

    @Before public void setUp() throws Exception {
        Application app = (Application) instrumentation.getTargetContext().getApplicationContext();
        preferences = PreferenceManager.getDefaultSharedPreferences(app);
        hadPaneSplitRatio = preferences.contains(PANE_SPLIT_RATIO_KEY);
        originalPaneSplitRatio = preferences.getFloat(PANE_SPLIT_RATIO_KEY, 0.5f);
        preferences.edit().putFloat(PANE_SPLIT_RATIO_KEY, 0.5f).commit();
        // Prevent the app's all-files-access Settings screen from obscuring the
        // activity between tests. This affects only the isolated test package.
        String permissionCommand = Build.VERSION.SDK_INT >= 30
                ? "appops set " + app.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow"
                : "pm grant " + app.getPackageName() + " android.permission.WRITE_EXTERNAL_STORAGE";
        try (ParcelFileDescriptor.AutoCloseInputStream stream = new ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.getUiAutomation().executeShellCommand(permissionCommand))) {
            byte[] buffer = new byte[256];
            while (stream.read(buffer) != -1) { /* wait for the shell command */ }
        }
        dir = new File(app.getCacheDir(), "pane-listing-" + System.nanoTime());
        assertTrue(dir.mkdirs());
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(MainActivity.class.getName(), null, false);
        app.startActivity(new Intent(app, MainActivity.class).putExtra("locatePath", dir.getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        main = (MainActivity) instrumentation.waitForMonitorWithTimeout(monitor, 120000);
        instrumentation.removeMonitor(monitor);
        assertNotNull(main);
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (main != null) instrumentation.runOnMainSync(() -> main.finish());
        if (preferences != null) {
            SharedPreferences.Editor editor = preferences.edit();
            if (hadPaneSplitRatio) editor.putFloat(PANE_SPLIT_RATIO_KEY, originalPaneSplitRatio);
            else editor.remove(PANE_SPLIT_RATIO_KEY);
            editor.commit();
        }
    }

    private void paneGesture(int pane, boolean cancel, boolean openDrawer) {
        instrumentation.runOnMainSync(() -> {
            RecyclerView list = main.findViewById(pane == 1 ? R.id.listViewPane1 : R.id.listViewPane2);
            Rect bounds = new Rect();
            assertTrue(list.getGlobalVisibleRect(bounds));
            float x = bounds.exactCenterX();
            float y = bounds.top + bounds.height() * 0.75f;
            long start = SystemClock.uptimeMillis();
            dispatchPaneTouch(start, start, MotionEvent.ACTION_DOWN, x, y);
            assertEquals("touch down must not select a pane", 3 - pane, main.lastPaneSelected);
            dispatchPaneTouch(start, start + 20, MotionEvent.ACTION_MOVE, x, y - 100);
            if (openDrawer) main.drawerLayout.openDrawer(GravityCompat.START, false);
            dispatchPaneTouch(start, start + 40,
                    cancel ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP, x, y - 100);
        });
    }

    private void dispatchPaneTouch(long downTime, long eventTime, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0);
        try { main.dispatchTouchEvent(event); }
        finally { event.recycle(); }
    }

    private void dispatchDividerTouch(View divider, long downTime, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0);
        try { divider.dispatchTouchEvent(event); }
        finally { event.recycle(); }
    }

    @Test public void dividerDragResizesAndRestoresPaneWidths() throws Exception {
        int[] initialPaneWidth = new int[1];
        instrumentation.runOnMainSync(() -> {
            View panesRow = main.findViewById(R.id.panesRow);
            View divider = main.findViewById(R.id.panesDividerHandle);
            View exitButton = main.findViewById(R.id.paneResizeExitButton);
            assertNotNull(panesRow);
            assertNotNull(divider);
            assertNotNull(exitButton);
            assertTrue("pane row must be measured", panesRow.getWidth() > 0);
            assertEquals(main.getString(R.string.resize_panes), divider.getContentDescription());
            assertEquals("divider must stay hidden by default", View.GONE, divider.getVisibility());
            assertFalse("divider must not accept touches by default", divider.isClickable());
            assertEquals("exit control must stay hidden by default", View.GONE, exitButton.getVisibility());
            assertEquals("drag icon must remain available in resize mode", View.VISIBLE,
                    divider.findViewById(R.id.panesDividerDragIcon).getVisibility());

            main.getRightMenu().build();
            RecyclerView rightMenu = main.findViewById(R.id.rightMenuList);
            assertNotNull("right sidebar list must exist", rightMenu);
            assertTrue("right sidebar must expose the resize action",
                    rightMenu.getAdapter() instanceof RightMenuAdapter);
            RightMenuAdapter menuAdapter = (RightMenuAdapter) rightMenu.getAdapter();
            boolean hasResizeAction = false;
            for (int i = 0; i < menuAdapter.getItemCount(); i++) {
                RightMenuAdapter.RightEntry entry = menuAdapter.getEntry(i);
                if (entry != null && RightMenuOrder.RESIZE_PANES.equals(entry.id())) {
                    hasResizeAction = true;
                    break;
                }
            }
            assertTrue("right sidebar must contain the resize action", hasResizeAction);

            float unchangedRatio = preferences.getFloat(PANE_SPLIT_RATIO_KEY, 0.5f);
            assertTrue("sidebar action must enable resize mode",
                    main.getRightMenu().executeAction(RightMenuOrder.RESIZE_PANES));
            assertEquals(View.VISIBLE, divider.getVisibility());
            assertTrue(divider.isClickable());
            assertTrue("exit control must appear in resize mode", exitButton.getVisibility() == View.VISIBLE);
            assertTrue("exit control must stop resize mode", exitButton.performClick());
            assertEquals(View.GONE, divider.getVisibility());
            assertEquals(View.GONE, exitButton.getVisibility());

            long idleDownTime = SystemClock.uptimeMillis();
            float idleX = divider.getWidth() / 2f;
            float idleY = divider.getHeight() / 2f;
            dispatchDividerTouch(divider, idleDownTime, MotionEvent.ACTION_DOWN, idleX, idleY);
            dispatchDividerTouch(divider, idleDownTime, MotionEvent.ACTION_MOVE, idleX + 60f, idleY);
            dispatchDividerTouch(divider, idleDownTime, MotionEvent.ACTION_UP, idleX + 60f, idleY);
            assertEquals("hidden divider must not change the saved ratio", unchangedRatio,
                    preferences.getFloat(PANE_SPLIT_RATIO_KEY, 0.5f), 0.0001f);

            assertTrue("sidebar action must re-enable resize mode",
                    main.getRightMenu().executeAction(RightMenuOrder.RESIZE_PANES));
        });
        instrumentation.waitForIdleSync();

        instrumentation.runOnMainSync(() -> {
            View panesRow = main.findViewById(R.id.panesRow);
            View divider = main.findViewById(R.id.panesDividerHandle);
            View pane1 = main.findViewById(R.id.swipeRefreshPane1);
            assertEquals(View.VISIBLE, divider.getVisibility());
            assertTrue("visible divider must meet the touch-target size",
                    divider.getWidth() >= main.getResources().getDimensionPixelSize(R.dimen.mp_touch_target));
            int availableWidth = panesRow.getWidth() - divider.getWidth();
            assertTrue("both panes must have available width", availableWidth > 0);
            initialPaneWidth[0] = pane1.getWidth();
            float centerX = divider.getWidth() / 2f;
            float distance = Math.min(56f * main.getResources().getDisplayMetrics().density,
                    availableWidth / 4f);
            float direction = panesRow.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1f : 1f;
            float centerY = divider.getHeight() / 2f;
            long downTime = SystemClock.uptimeMillis();
            float dragX = centerX + direction * distance;
            dispatchDividerTouch(divider, downTime, MotionEvent.ACTION_DOWN, centerX, centerY);
            dispatchDividerTouch(divider, downTime, MotionEvent.ACTION_MOVE,
                    dragX, centerY);
            dispatchDividerTouch(divider, downTime, MotionEvent.ACTION_UP, dragX, centerY);
        });
        instrumentation.waitForIdleSync();

        int[] resizedPaneWidth = new int[1];
        float[] savedRatio = new float[1];
        instrumentation.runOnMainSync(() -> {
            resizedPaneWidth[0] = main.<View>findViewById(R.id.swipeRefreshPane1).getWidth();
            savedRatio[0] = preferences.getFloat(PANE_SPLIT_RATIO_KEY, 0.5f);
        });
        assertTrue("drag must resize pane 1", resizedPaneWidth[0] > initialPaneWidth[0]);
        assertTrue("drag must persist a larger pane 1 ratio", savedRatio[0] > 0.5f);

        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(MainActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> main.recreate());
        MainActivity recreated = (MainActivity) instrumentation.waitForMonitorWithTimeout(monitor, 30000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("activity must be recreated", recreated);
        main = recreated;
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            View panesRow = main.findViewById(R.id.panesRow);
            View divider = main.findViewById(R.id.panesDividerHandle);
            View pane1 = main.findViewById(R.id.swipeRefreshPane1);
            View exitButton = main.findViewById(R.id.paneResizeExitButton);
            int availableWidth = divider.getVisibility() == View.GONE
                    ? panesRow.getWidth()
                    : panesRow.getWidth() - divider.getWidth();
            int expectedWidth = Math.round(savedRatio[0] * availableWidth);
            assertEquals("saved split ratio must restore after recreation", expectedWidth, pane1.getWidth());
            assertEquals("resize mode must reset after recreation", View.GONE, divider.getVisibility());
            assertEquals("exit control must reset after recreation", View.GONE, exitButton.getVisibility());
        });
    }

    @Test public void completedScrollSelectsEitherPane() {
        for (int pane : new int[]{1, 2}) {
            final int otherPane = 3 - pane;
            instrumentation.runOnMainSync(() -> main.paneStateOps.setCurrentPane(otherPane));
            paneGesture(pane, false, false);
            assertEquals(pane, main.lastPaneSelected);
        }
    }

    @Test public void cancelledBackTouchDoesNotSelectEitherPane() {
        for (int pane : new int[]{1, 2}) {
            final int otherPane = 3 - pane;
            instrumentation.runOnMainSync(() -> main.paneStateOps.setCurrentPane(otherPane));
            paneGesture(pane, true, false);
            assertEquals(otherPane, main.lastPaneSelected);
        }
    }

    @Test public void drawerTakingOverTouchDoesNotSelectPane() {
        instrumentation.runOnMainSync(() -> main.paneStateOps.setCurrentPane(2));
        paneGesture(1, false, true);
        assertEquals(2, main.lastPaneSelected);
    }

    private static class ListedFolder extends File {
        final File[] children;
        final CountDownLatch entered;
        final CountDownLatch release;
        ListedFolder(File parent, String name, File[] children, CountDownLatch entered, CountDownLatch release) {
            super(parent, name);
            this.children = children;
            this.entered = entered;
            this.release = release;
        }
        @Override public boolean isDirectory() { return true; }
        @Override public File[] listFiles(FileFilter filter) {
            if (entered != null) entered.countDown();
            if (release != null) {
                try { if (!release.await(20, TimeUnit.SECONDS)) throw new IllegalStateException("test timed out"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }
            return children;
        }
    }

    private void assertPane(boolean pane1, File folder, String expected) {
        assertEquals(folder.getAbsolutePath(), (pane1 ? main.pane1Folder : main.pane2Folder).getAbsolutePath());
        RecyclerView pane = main.findViewById(pane1 ? R.id.listViewPane1 : R.id.listViewPane2);
        MainFilesArrayAdapter adapter = (MainFilesArrayAdapter) pane.getAdapter();
        assertNotNull(adapter);
        File[] shown = adapter.getShownFiles();
        assertEquals(2, shown.length);
        assertEquals(expected, shown[1].getName());
        assertTrue(shown[1] instanceof ShizukuFile);
    }

    @Test public void shizukuEntriesBindOnFirstNavigationInEitherPane() throws Exception {
        for (boolean pane1 : new boolean[]{true, false}) {
            File target = new File(dir, pane1 ? "one" : "two");
            File[] listing = new ShizukuFile[]{new ShizukuFile(new File(target, "Telegram").getAbsolutePath(), true, 0)};
            ListedFolder folder = new ListedFolder(dir, target.getName(), listing, null, null);
            CountDownLatch bound = new CountDownLatch(1);
            instrumentation.runOnMainSync(() -> main.loadFolderInPaneAsync(folder, pane1, true, bound::countDown));
            assertTrue("first listing was not bound", bound.await(30, TimeUnit.SECONDS));
            instrumentation.runOnMainSync(() -> assertPane(pane1, folder, "Telegram"));
        }
    }

    @Test public void slowOldListingCannotReplaceNewNavigation() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1), bound = new CountDownLatch(1);
        AtomicBoolean oldBound = new AtomicBoolean(false);
        File firstPath = new File(dir, "slow");
        ListedFolder slow = new ListedFolder(dir, "slow", new ShizukuFile[]{
                new ShizukuFile(new File(firstPath, "old").getAbsolutePath(), true, 0)}, entered, release);
        File nextPath = new File(dir, "new");
        ListedFolder next = new ListedFolder(dir, "new", new ShizukuFile[]{
                new ShizukuFile(new File(nextPath, "new-child").getAbsolutePath(), true, 0)}, null, null);
        instrumentation.runOnMainSync(() -> main.loadFolderInPaneAsync(slow, true, true, () -> oldBound.set(true)));
        assertTrue(entered.await(20, TimeUnit.SECONDS));
        instrumentation.runOnMainSync(() -> main.loadFolderInPaneAsync(next, true, true, bound::countDown));
        release.countDown();
        assertTrue(bound.await(30, TimeUnit.SECONDS));
        instrumentation.runOnMainSync(() -> {
            assertFalse(oldBound.get());
            assertPane(true, next, "new-child");
        });
    }
}
