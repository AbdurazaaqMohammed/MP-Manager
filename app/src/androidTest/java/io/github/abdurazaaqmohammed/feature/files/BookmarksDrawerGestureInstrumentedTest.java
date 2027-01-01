package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.ui.main.BookmarksLazyInitOps;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Bookmarks drawer gestures: a swipe that starts horizontally must keep the
 * drawer open when the finger moves down before it lifts.
 */
@SdkSuppress(minSdkVersion = 29)
public class BookmarksDrawerGestureInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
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
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> BookmarksLazyInitOps.openBookmarksDrawer(host));
        pollUntil(() -> host.isBookmarksDrawerOpen, "Bookmarks drawer opens");
        awaitDrawerSettled();
    }

    /** Waits until the open animation stops so the baseline top is stable. */
    private void awaitDrawerSettled() throws Exception {
        int last = -1;
        int stable = 0;
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline && stable < 3) {
            int top = drawerTop();
            if (top == last) stable++;
            else {
                stable = 0;
                last = top;
            }
            Thread.sleep(100);
        }
        assertTrue("Bookmarks drawer settled", stable >= 3);
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                try {
                    host.closeBookmarksDrawer();
                } catch (Exception ignored) {
                }
                host.finish();
            });
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
        }
    }

    @Test public void horizontalThenDownKeepsDrawerOpen() throws Exception {
        int expandedTop = drawerTop();
        int draggedTop = dispatchGesture(new float[][]{
                {-60, 0}, {-120, 0}, {-180, 0}, {-240, 10},
                {-240, 80}, {-240, 150}, {-240, 220}, {-240, 290}
        });
        assertTrue("Sheet does not move down after a horizontal drag: "
                        + expandedTop + " -> " + draggedTop,
                draggedTop <= expandedTop + 4);
        Thread.sleep(500);
        assertTrue("Drawer stays open after a horizontal then down drag",
                host.isBookmarksDrawerOpen);
    }

    @Test public void downWobbleThenHorizontalThenDownKeepsDrawerOpen() throws Exception {
        int expandedTop = drawerTop();
        int draggedTop = dispatchGesture(new float[][]{
                {10, 34}, {12, 40}, {80, 45}, {150, 50},
                {160, 120}, {170, 200}, {180, 280}
        });
        assertTrue("Sheet does not move down after a down wobble then horizontal drag: "
                        + expandedTop + " -> " + draggedTop,
                draggedTop <= expandedTop + 4);
        Thread.sleep(500);
        assertTrue("Drawer stays open after a down wobble then horizontal drag",
                host.isBookmarksDrawerOpen);
    }

    @Test public void horizontalOnTabsThenDownKeepsDrawerOpen() throws Exception {
        int expandedTop = drawerTop();
        int draggedTop = dispatchGestureFrom(R.id.bookmarksTabs, new float[][]{
                {60, 0}, {120, 0}, {180, 0}, {180, 60},
                {180, 140}, {180, 220}, {180, 300}
        });
        assertTrue("Sheet does not move down after a horizontal drag on the tabs: "
                        + expandedTop + " -> " + draggedTop,
                draggedTop <= expandedTop + 4);
        Thread.sleep(500);
        assertTrue("Drawer stays open after a horizontal tab swipe then down drag",
                host.isBookmarksDrawerOpen);
    }

    /** Diagnostic: a clearly vertical drag must still be able to move the sheet. */
    @Test public void verticalDragFromPagerMovesSheet() throws Exception {
        int expandedTop = drawerTop();
        int draggedTop = dispatchGesture(new float[][]{
                {10, 100}, {15, 250}, {20, 400}, {25, 550}, {30, 700}
        });
        assertTrue("Sheet moves down on a vertical drag: "
                        + expandedTop + " -> " + draggedTop,
                draggedTop > expandedTop + 20);
    }

    private int drawerTop() throws Exception {
        int[] top = {0};
        instrumentation.runOnMainSync(() ->
                top[0] = host.findViewById(R.id.bookmarks_drawer).getTop());
        return top[0];
    }

    /** Dispatches the gesture and returns the drawer top before the finger lifts. */
    private int dispatchGesture(float[][] offsets) throws Exception {
        return dispatchGestureFrom(R.id.bookmarksPagerHost, offsets);
    }

    private int dispatchGestureFrom(int originId, float[][] offsets) throws Exception {
        View origin = host.findViewById(originId);
        int[] location = new int[2];
        instrumentation.runOnMainSync(() -> origin.getLocationInWindow(location));
        float startX = location[0] + origin.getWidth() / 2f;
        float startY = location[1] + origin.getHeight() / 2f;
        long downTime = SystemClock.uptimeMillis();
        int[] draggedTop = {0};
        instrumentation.runOnMainSync(() -> {
            View decor = host.getWindow().getDecorView();
            MotionEvent.PointerProperties[] props = {new MotionEvent.PointerProperties()};
            props[0].id = 0;
            props[0].toolType = MotionEvent.TOOL_TYPE_FINGER;
            MotionEvent.PointerCoords[] coords = {new MotionEvent.PointerCoords()};
            coords[0].pressure = 1f;
            coords[0].size = 1f;
            coords[0].x = startX;
            coords[0].y = startY;
            long time = downTime;
            send(decor, downTime, time, MotionEvent.ACTION_DOWN, props, coords);
            for (float[] offset : offsets) {
                time += 16;
                coords[0].x = startX + offset[0];
                coords[0].y = startY + offset[1];
                send(decor, downTime, time, MotionEvent.ACTION_MOVE, props, coords);
            }
            draggedTop[0] = host.findViewById(R.id.bookmarks_drawer).getTop();
            time += 16;
            send(decor, downTime, time, MotionEvent.ACTION_UP, props, coords);
        });
        instrumentation.waitForIdleSync();
        return draggedTop[0];
    }

    private static void send(View target, long downTime, long eventTime, int action,
                             MotionEvent.PointerProperties[] props,
                             MotionEvent.PointerCoords[] coords) {
        MotionEvent event = MotionEvent.obtain(downTime, eventTime, action, 1, props, coords,
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        try {
            target.dispatchTouchEvent(event);
        } finally {
            event.recycle();
        }
    }

    private void pollUntil(BooleanSupplier condition, String what) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(100);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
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
        edit.apply();
    }
}
