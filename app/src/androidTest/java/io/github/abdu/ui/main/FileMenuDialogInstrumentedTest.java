package io.github.abdu.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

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
import androidx.recyclerview.widget.GridLayoutManager;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.files.FileMenuOrder;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.main.FileMenuDialog;

/**
 * FileMenuDialog grid branch (Wave B settings intake): builder-context
 * construction with the two-column grid, 48dp edit button and grid rows,
 * long-press hint chrome, and tap/long-press action dispatch. The
 * bottom-sheet branch inflates via the sheet's own context (the
 * builder-context equivalent for `BottomSheetDialog`) with the
 * linear list and drag handle.
 */
@SdkSuppress(minSdkVersion = 29)
public class FileMenuDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fontFile = new File(context.getFilesDir(), "file-menu-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath())
                .putBoolean("filemenu_two_column", true)
                .remove("filemenu_long_press_hint_dismissed").commit()));
        AppFont.invalidate();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void gridDialogHintAndDispatch() throws Exception {
        List<FileMenuOrder.MenuItem> items = List.of(
                new FileMenuOrder.MenuItem(FileMenuOrder.COPY, "Copy"),
                new FileMenuOrder.MenuItem(FileMenuOrder.MOVE, "Move"),
                new FileMenuOrder.MenuItem("open", "Open"));
        AtomicReference<String> action = new AtomicReference<>();
        AtomicReference<String> longPressAction = new AtomicReference<>();
        Set<String> longPressIds = Set.of(FileMenuOrder.COPY);

        instrumentation.runOnMainSync(() -> FileMenuDialog.show(host, "Foo.java",
                items, false, Set.of(), id -> action.set(id),
                id -> longPressAction.set(id), longPressIds));
        View dialog = pollMenuDialog(30_000);
        assertNotNull("Grid file menu shown", dialog);
        pollUntil(() -> {
            RecyclerView list = dialog.findViewById(R.id.fileMenuList);
            return list != null && list.getLayoutManager() instanceof GridLayoutManager
                    && list.getChildCount() > 0;
        }, "Grid rows laid out");

        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(R.id.fileMenuTitle);
            assertEquals("Foo.java", String.valueOf(title.getText()));
            assertAppFont(title, "menu title");
            RecyclerView list = dialog.findViewById(R.id.fileMenuList);
            GridLayoutManager manager = (GridLayoutManager) list.getLayoutManager();
            assertEquals("Two-column grid", 2, manager.getSpanCount());
            View firstRow = list.getChildAt(0);
            assertTrue("Grid row keeps 48dp", firstRow.getHeight() >= dp(48));
            assertAppFont((TextView) firstRow.findViewById(R.id.menuItemLabel), "grid row label");
            View edit = dialog.findViewById(R.id.fileMenuEditButton);
            assertTrue("Edit button keeps 48dp",
                    edit.getWidth() >= dp(48) && edit.getHeight() >= dp(48));
            View hint = dialog.findViewById(R.id.fileMenuLongPressHint);
            assertEquals("Long-press hint visible", View.VISIBLE, hint.getVisibility());
            View hintClose = dialog.findViewById(R.id.fileMenuLongPressHintClose);
            assertTrue("Hint close keeps 48dp",
                    hintClose.getWidth() >= dp(48) && hintClose.getHeight() >= dp(48));
            assertTrue("Hint close click handled", hintClose.performClick());
        });
        pollUntil(() -> dialog.findViewById(R.id.fileMenuLongPressHint).getVisibility()
                == View.GONE, "Hint dismissed via close");
        assertTrue("Hint dismissal persisted",
                prefs.getBoolean("filemenu_long_press_hint_dismissed", false));

        // Tap dispatch: row click dismisses and delivers the item id.
        View row = firstRow(dialog, "Copy");
        instrumentation.runOnMainSync(() -> assertTrue(row.performClick()));
        awaitDetached(dialog);
        pollUntil(() -> FileMenuOrder.COPY.equals(action.get()), "Tap dispatched copy id");

        // Long-press dispatch on a fresh showing.
        instrumentation.runOnMainSync(() -> FileMenuDialog.show(host, "Foo.java",
                items, false, Set.of(), id -> action.set(id),
                id -> longPressAction.set(id), longPressIds));
        View dialog2 = pollMenuDialog(30_000);
        assertNotNull("Grid file menu reshown", dialog2);
        pollUntil(() -> {
            RecyclerView list = dialog2.findViewById(R.id.fileMenuList);
            return list != null && list.getChildCount() > 0;
        }, "Grid rows laid out again");
        View copyRow = firstRow(dialog2, "Copy");
        instrumentation.runOnMainSync(() -> assertTrue(copyRow.performLongClick()));
        awaitDetached(dialog2);
        pollUntil(() -> FileMenuOrder.COPY.equals(longPressAction.get()),
                "Long-press dispatched copy id");
    }

    @Test public void sheetBranchViaSheetContextDispatches() throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putBoolean("filemenu_two_column", false).commit()));
        List<FileMenuOrder.MenuItem> items = List.of(
                new FileMenuOrder.MenuItem(FileMenuOrder.COPY, "Copy"),
                new FileMenuOrder.MenuItem("open", "Open"));
        AtomicReference<String> action = new AtomicReference<>();

        instrumentation.runOnMainSync(() -> FileMenuDialog.show(host, "Foo.java",
                items, false, Set.of(), id -> action.set(id)));
        View sheet = pollMenuDialog(30_000);
        assertNotNull("Sheet file menu shown", sheet);
        pollUntil(() -> {
            RecyclerView list = sheet.findViewById(R.id.fileMenuList);
            return list != null && list.getLayoutManager() != null
                    && !(list.getLayoutManager() instanceof GridLayoutManager)
                    && list.getChildCount() > 0;
        }, "Sheet rows laid out in linear list");

        instrumentation.runOnMainSync(() -> {
            TextView title = sheet.findViewById(R.id.fileMenuTitle);
            assertEquals("Foo.java", String.valueOf(title.getText()));
            assertAppFont(title, "sheet title");
            assertEquals("Drag handle visible in sheet branch", View.VISIBLE,
                    sheet.findViewById(R.id.fileMenuHandle).getVisibility());
            RecyclerView list = sheet.findViewById(R.id.fileMenuList);
            View firstRow = list.getChildAt(0);
            assertTrue("Sheet row keeps 48dp", firstRow.getHeight() >= dp(48));
            assertAppFont((TextView) firstRow.findViewById(R.id.menuItemLabel),
                    "sheet row label");
            View edit = sheet.findViewById(R.id.fileMenuEditButton);
            assertTrue("Sheet edit button keeps 48dp",
                    edit.getWidth() >= dp(48) && edit.getHeight() >= dp(48));
        });

        View row = firstRow(sheet, "Copy");
        instrumentation.runOnMainSync(() -> assertTrue(row.performClick()));
        awaitDetached(sheet);
        pollUntil(() -> FileMenuOrder.COPY.equals(action.get()),
                "Sheet tap dispatched copy id");
    }

    private View firstRow(View dialog, String label) {
        RecyclerView list = dialog.findViewById(R.id.fileMenuList);
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            for (TextView text : all(row, TextView.class)) {
                if (text.getText() != null && text.getText().toString().startsWith(label)) {
                    return row;
                }
            }
        }
        throw new AssertionError("Row not found: " + label);
    }

    private View pollMenuDialog(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                if (root.findViewById(R.id.fileMenuList) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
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

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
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
