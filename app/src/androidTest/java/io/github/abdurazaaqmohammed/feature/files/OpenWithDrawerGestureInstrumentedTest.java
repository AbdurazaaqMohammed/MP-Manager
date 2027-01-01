package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.ui.main.DrawerFlowOps;
import io.github.abdurazaaqmohammed.ui.files.FileOpener;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.core.view.GravityCompat;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Open With drawer gestures (Wave C runtime review): an edge swipe must
 * not open the sidebar drawer behind the modal Open With dialog, and the
 * same swipe opens it normally once the dialog is dismissed.
 */
@SdkSuppress(minSdkVersion = 29)
public class OpenWithDrawerGestureInstrumentedTest {

    private static final String FILE_NAME = "sample.txt";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences openWithPrefs;
    private Map<String, ?> openWithBefore;
    private File fixture;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        openWithPrefs = context.getSharedPreferences("open_with_prefs", Context.MODE_PRIVATE);
        openWithBefore = new HashMap<>(openWithPrefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fixture = new File(context.getCacheDir(), FILE_NAME);
        Files.write(fixture.toPath(), "hello".getBytes(StandardCharsets.UTF_8));
        instrumentation.runOnMainSync(() -> {
            prefs.edit().putBoolean("openwith_use_actual_mime", false).commit();
            openWithPrefs.edit().remove("open_with_order").remove("open_with_hidden").commit();
            ThemeRegistry.reload(context);
        });
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                try {
                    DrawerFlowOps.closeSidebarDrawer(host);
                } catch (Exception ignored) {
                }
                host.finish();
            });
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                restore(openWithPrefs, openWithBefore);
                ThemeRegistry.reload(context);
            });
        }
        if (fixture != null && fixture.exists()) fixture.delete();
    }

    @Test public void edgeSwipeBlockedByDialogThenOpensAfterDismiss() throws Exception {
        assertFalse("Drawer starts closed", isSidebarOpen());

        View dialog = showOpenWithDialog();
        assertNotNull("Open-with dialog shown", dialog);
        pollUntil(dialog::hasWindowFocus, "Open-with dialog owns input focus");

        // Edge swipe while the modal dialog shows: drawer must stay shut.
        edgeSwipeFromStart();
        Thread.sleep(900);
        assertFalse("Drawer stays closed behind the modal dialog", isSidebarOpen());
        assertTrue("Dialog still showing after blocked swipe",
                dialog.isAttachedToWindow());

        // Dismiss via Cancel, then the same swipe opens the drawer.
        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        for (int attempt = 0; attempt < 3 && !isSidebarOpen(); attempt++) {
            edgeSwipeFromStartViaDecor();
            Thread.sleep(600);
        }
        pollUntil(this::isSidebarOpen,
                "Edge swipe opens the sidebar after dismiss; lockMode="
                        + host.drawerLayout.getDrawerLockMode(GravityCompat.START)
                        + " visible=" + host.drawerLayout.isDrawerVisible(GravityCompat.START));

        instrumentation.runOnMainSync(() -> DrawerFlowOps.closeSidebarDrawer(host));
        pollUntil(() -> !isSidebarOpen(), "Drawer closes programmatically");
    }

    private boolean isSidebarOpen() {
        return host.isSidebarDrawerOpen
                || host.drawerLayout != null
                        && host.drawerLayout.isDrawerOpen(GravityCompat.START);
    }

    private View showOpenWithDialog() throws Exception {
        FileOpener opener = new FileOpener(host, new DialogUtil(host), true,
                null, null, null);
        instrumentation.runOnMainSync(() -> opener.showOpenWithDialog(fixture, FILE_NAME));
        String title = context.getString(R.string.open_with) + ": " + FILE_NAME;
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                if (findText(root, title) != null && find(root, RecyclerView.class) != null) {
                    return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    // Decor-level dispatch for the post-dismiss leg: injected drag
    // events do not engage DrawerLayout's ViewDragHelper in this
    // harness (taps/long-presses inject fine), while the blocked leg
    // above uses real injection so its modality assertion stays honest.
    private void edgeSwipeFromStartViaDecor() throws Exception {
        int widthPx = context.getResources().getDisplayMetrics().widthPixels;
        int heightPx = context.getResources().getDisplayMetrics().heightPixels;
        float startX = 4;
        float endX = widthPx * 0.45f;
        float y = heightPx * 0.5f;
        long start = SystemClock.uptimeMillis();
        instrumentation.runOnMainSync(() -> {
            View decor = host.getWindow().getDecorView();
            MotionEvent down = MotionEvent.obtain(start, start,
                    MotionEvent.ACTION_DOWN, startX, y, 0);
            decor.dispatchTouchEvent(down);
            down.recycle();
            int steps = 12;
            for (int i = 1; i <= steps; i++) {
                long at = start + i * 25L;
                float x = startX + (endX - startX) * i / steps;
                MotionEvent move = MotionEvent.obtain(start, at,
                        MotionEvent.ACTION_MOVE, x, y, 0);
                decor.dispatchTouchEvent(move);
                move.recycle();
            }
            MotionEvent up = MotionEvent.obtain(start, SystemClock.uptimeMillis(),
                    MotionEvent.ACTION_UP, endX, y, 0);
            decor.dispatchTouchEvent(up);
            up.recycle();
        });
        instrumentation.waitForIdleSync();
    }

    private void edgeSwipeFromStart() throws Exception {
        int widthPx = context.getResources().getDisplayMetrics().widthPixels;
        int heightPx = context.getResources().getDisplayMetrics().heightPixels;
        float startX = 4;
        float endX = widthPx * 0.45f;
        float y = heightPx * 0.5f;
        long start = SystemClock.uptimeMillis();
        // Explicit touchscreen source/tool type: DrawerLayout's drag
        // helper ignores events without a finger pointer source.
        MotionEvent.PointerProperties[] props = {new MotionEvent.PointerProperties()};
        props[0].id = 0;
        props[0].toolType = MotionEvent.TOOL_TYPE_FINGER;
        MotionEvent.PointerCoords[] coords = {new MotionEvent.PointerCoords()};
        coords[0].x = startX;
        coords[0].y = y;
        coords[0].pressure = 1.0f;
        MotionEvent down = MotionEvent.obtain(start, start, MotionEvent.ACTION_DOWN,
                1, props, coords, 0, 0, 1.0f, 1.0f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
        instrumentation.getUiAutomation().injectInputEvent(down, true);
        down.recycle();
        int steps = 12;
        for (int i = 1; i <= steps; i++) {
            long at = start + i * 25L;
            float x = startX + (endX - startX) * i / steps;
            coords[0].x = x;
            MotionEvent move = MotionEvent.obtain(start, at, MotionEvent.ACTION_MOVE,
                    1, props, coords, 0, 0, 1.0f, 1.0f, 0, 0,
                    android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
            instrumentation.getUiAutomation().injectInputEvent(move, true);
            move.recycle();
            Thread.sleep(25);
        }
        long upAt = SystemClock.uptimeMillis();
        coords[0].x = endX;
        MotionEvent up = MotionEvent.obtain(start, upAt, MotionEvent.ACTION_UP,
                1, props, coords, 0, 0, 1.0f, 1.0f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
        instrumentation.getUiAutomation().injectInputEvent(up, true);
        up.recycle();
        instrumentation.waitForIdleSync();
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", attached[0]);
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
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
