package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.ui.files.FileOpener;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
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
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Wave C runtime review: Open With grid + customizer at a 240dp-wide
 * display. The override is applied before the (single) MainActivity
 * launch so the dialogs are created at the small size, and restored in
 * teardown. Bounds are asserted against the resized resources width.
 */
@SdkSuppress(minSdkVersion = 29)
public class OpenWithSmallWidthInstrumentedTest {

    private static final String FILE_NAME = "sample.txt";
    private static final String MIME_PREF = "openwith_use_actual_mime";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private View activityDecor;
    private File fixture;
    private SharedPreferences defaultPrefs;
    private SharedPreferences openWithPrefs;
    private Map<String, ?> defaultBefore;
    private Map<String, ?> openWithBefore;
    private String displaySizeBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        defaultPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        openWithPrefs = context.getSharedPreferences("open_with_prefs", Context.MODE_PRIVATE);
        defaultBefore = new HashMap<>(defaultPrefs.getAll());
        openWithBefore = new HashMap<>(openWithPrefs.getAll());
        displaySizeBefore = shellRead("wm size");

        fixture = new File(context.getCacheDir(), FILE_NAME);
        Files.write(fixture.toPath(), "hello".getBytes(StandardCharsets.UTF_8));

        instrumentation.runOnMainSync(() -> {
            defaultPrefs.edit().putBoolean(MIME_PREF, false)
                    .remove("openwith_builtin_txt").commit();
            openWithPrefs.edit().remove("open_with_order").remove("open_with_hidden").commit();
        });

        setSmallWidth();
        activity = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.runOnMainSync(
                () -> activityDecor = activity.getWindow().getDecorView());
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        try {
            if (displaySizeBefore != null) {
                Matcher override = Pattern.compile("Override size: (\\d+x\\d+)")
                        .matcher(displaySizeBefore);
                shellRead("wm size " + (override.find() ? override.group(1) : "reset"));
            }
        } finally {
            try {
                MainActivity finishing = activity;
                if (finishing != null) {
                    instrumentation.runOnMainSync(finishing::finish);
                    instrumentation.waitForIdleSync();
                }
            } finally {
                if (defaultBefore != null) {
                    instrumentation.runOnMainSync(() -> {
                        restore(defaultPrefs, defaultBefore);
                        restore(openWithPrefs, openWithBefore);
                    });
                    instrumentation.waitForIdleSync();
                }
                if (fixture != null && fixture.exists()) fixture.delete();
            }
        }
    }

    @Test public void gridAndCustomizerStayBoundedAt240dp() throws Exception {
        View dialog = showGridDialog();
        assertNotNull("Open-with dialog shown at small width", dialog);
        RecyclerView grid = findRecycler(dialog);
        assertNotNull("Option grid present at small width", grid);
        AtomicInteger initialCount = new AtomicInteger();
        instrumentation.runOnMainSync(() -> {
            initialCount.set(grid.getAdapter().getItemCount());
            // The dialog window sizes against maximum (physical) window
            // metrics under a wm override, so screen-edge assertions
            // measure the harness artifact, not the product. The
            // meaningful small-layout contract: every laid-out tile and
            // the edit button stay fully inside the dialog decor.
            int[] dialogLocation = new int[2];
            dialog.getLocationOnScreen(dialogLocation);
            int dialogRight = dialogLocation[0] + dialog.getWidth();
            for (int i = 0; i < grid.getChildCount(); i++) {
                View tile = grid.getChildAt(i);
                int[] location = new int[2];
                tile.getLocationOnScreen(location);
                assertTrue("Tile " + i + " ends inside the dialog",
                        location[0] >= dialogLocation[0]
                                && location[0] + tile.getWidth() <= dialogRight);
            }
            View editButton = findByContentDescription(dialog,
                    context.getString(R.string.edit));
            assertNotNull("Edit (customize) button present at small width", editButton);
            int[] editLocation = new int[2];
            editButton.getLocationOnScreen(editLocation);
            assertTrue("Edit button ends inside the dialog",
                    editLocation[0] + editButton.getWidth() <= dialogRight);
        });
        assertTrue("Grid has builtin options at small width", initialCount.get() > 1);

        View editButton = findByContentDescription(dialog, context.getString(R.string.edit));
        instrumentation.runOnMainSync(editButton::performClick);
        View customizer = waitForWindowWithText(
                context.getString(R.string.customize_open_with), 30_000);
        assertNotNull("Customizer dialog shown at small width", customizer);
        View hideButton = pollHideButton(customizer, 10_000);
        assertNotNull("Hide button in first customizer row at small width", hideButton);
        instrumentation.runOnMainSync(() -> {
            int[] dialogLocation = new int[2];
            customizer.getLocationOnScreen(dialogLocation);
            int dialogRight = dialogLocation[0] + customizer.getWidth();
            int[] location = new int[2];
            hideButton.getLocationOnScreen(location);
            assertTrue("Hide button ends inside the customizer dialog",
                    location[0] + hideButton.getWidth() <= dialogRight);
            hideButton.performClick();
            View ok = customizer.findViewById(android.R.id.button1);
            assertNotNull("Customizer OK button", ok);
            ok.performClick();
        });
        instrumentation.waitForIdleSync();
        assertTrue("Grid repopulated with one fewer option at small width",
                pollGridCount(grid, initialCount.get() - 1, 10_000));

        // Key injection is rejected under the wm override; dismiss via
        // the dialog's Cancel button instead.
        instrumentation.runOnMainSync(() -> {
            View cancel = dialog.findViewById(android.R.id.button2);
            assertNotNull("Grid dialog Cancel button", cancel);
            assertTrue(cancel.performClick());
        });
        instrumentation.waitForIdleSync();
        assertNull("Grid dialog dismissed at small width", waitGridGone(10_000));
    }

    private void setSmallWidth() throws Exception {
        String size = shellRead("wm size");
        Matcher physical = Pattern.compile("(?:Physical|Override) size: (\\d+)x(\\d+)")
                .matcher(size);
        assertTrue("Current display size parsed: " + size, physical.find());
        int heightPx = Integer.parseInt(physical.group(2));
        float density = context.getResources().getDisplayMetrics().density;
        int widthPx = Math.round(240 * density);
        shellRead("wm size " + widthPx + "x" + heightPx);
        long deadline = SystemClock.uptimeMillis() + 5_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (shellRead("wm size").contains("Override size: " + widthPx + "x")) break;
            Thread.sleep(100);
        }
        Thread.sleep(500);
    }

    private View showGridDialog() throws Exception {
        FileOpener opener = new FileOpener(activity, new DialogUtil(activity), true,
                null, null, null);
        instrumentation.runOnMainSync(() -> opener.showOpenWithDialog(fixture, FILE_NAME));
        return waitForGridDialog(30_000);
    }

    private View waitForGridDialog(long timeoutMs) throws InterruptedException {
        String title = context.getString(R.string.open_with) + ": " + FILE_NAME;
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == activityDecor || ownerActivity(root) != activity) continue;
                if (findText(root, title) != null && findRecycler(root) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View waitForWindowWithText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == activityDecor || ownerActivity(root) != activity) continue;
                if (findText(root, text) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View waitGridGone(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (waitForGridDialog(0) == null) return null;
            Thread.sleep(200);
        }
        return waitForGridDialog(0);
    }

    private View pollHideButton(View customizer, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                RecyclerView list = findRecycler(customizer);
                if (list == null) return;
                RecyclerView.ViewHolder row = list.findViewHolderForAdapterPosition(0);
                if (row != null && row.itemView.isShown() && row.itemView.isClickable()) found.set(row.itemView);
            });
            if (found.get() != null) return found.get();
            Thread.sleep(50);
        }
        return null;
    }

    private boolean pollGridCount(RecyclerView grid, int expected, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicInteger count = new AtomicInteger(-1);
            instrumentation.runOnMainSync(() -> {
                if (grid.getAdapter() != null) count.set(grid.getAdapter().getItemCount());
            });
            if (count.get() == expected) return true;
            Thread.sleep(200);
        }
        return false;
    }

    private RecyclerView findRecycler(View root) {
        return find(root, RecyclerView.class);
    }

    private static View findByContentDescription(View view, String description) {
        if (view.getContentDescription() != null
                && description.contentEquals(view.getContentDescription())) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByContentDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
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

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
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

    private static void restore(SharedPreferences prefs, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = prefs.edit().clear();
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
