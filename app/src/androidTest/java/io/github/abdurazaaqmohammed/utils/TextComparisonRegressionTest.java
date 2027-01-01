package io.github.abdurazaaqmohammed.utils;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareTextActivity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Checks the comparison screen's real filter menu and system-save intent. */
public class TextComparisonRegressionTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private CompareTextActivity activity;
    private File left;
    private File right;
    private Menu menu;

    @Before public void prepare() throws Exception {
        left = File.createTempFile("compare-left-", ".txt", instrumentation.getTargetContext().getCacheDir());
        right = File.createTempFile("compare-right-", ".txt", instrumentation.getTargetContext().getCacheDir());
        try (FileOutputStream out = new FileOutputStream(left)) {
            out.write("shared\nold\ntail\n".getBytes(StandardCharsets.UTF_8));
        }
        try (FileOutputStream out = new FileOutputStream(right)) {
            out.write("shared\nnew\ntail\n".getBytes(StandardCharsets.UTF_8));
        }
        activity = (CompareTextActivity) instrumentation.startActivitySync(new Intent(
                instrumentation.getTargetContext(), CompareTextActivity.class)
                .putExtra("file1", left.getAbsolutePath()).putExtra("file2", right.getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        long deadline = System.currentTimeMillis() + 30000;
        while (System.currentTimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> ready.set(activity.findViewById(
                    R.id.text_compare_progress).getVisibility() != View.VISIBLE));
            if (ready.get()) break;
            Thread.sleep(100);
        }
        instrumentation.runOnMainSync(() -> {
            assertNotEquals(View.VISIBLE, activity.findViewById(R.id.text_compare_progress).getVisibility());
            menu = new PopupMenu(activity, activity.findViewById(R.id.compare_text_toolbar)).getMenu();
            activity.onCreateOptionsMenu(menu);
        });
        awaitOnMain("comparison fixture installed", 30000,
                () -> textAdapterCountOnMain(activity) == 3);
    }

    @After public void cleanup() {
        instrumentation.runOnMainSync(() -> { if (activity != null) activity.finish(); });
        if (left != null) left.delete();
        if (right != null) right.delete();
    }

    private void filter(int id, int expectedRows) {
        instrumentation.runOnMainSync(() -> {
            assertNotNull(menu.findItem(id));
            assertTrue(activity.onOptionsItemSelected(menu.findItem(id)));
            RecyclerView list = activity.findViewById(R.id.text_diff_list);
            assertNotNull(list.getAdapter());
            assertEquals(expectedRows, list.getAdapter().getItemCount());
        });
    }

    @Test public void filtersShowOnlyMatchingOrDifferingRows() {
        filter(R.id.action_filter_differences, 1);
        filter(R.id.action_filter_same, 2);
        filter(R.id.action_filter_all, 3);
    }

    @Test public void exportWritesFullDiffToReturnedDocumentUri() throws Exception {
        filter(R.id.action_filter_same, 2);
        File output = File.createTempFile("comparison-result-", ".diff",
                instrumentation.getTargetContext().getFilesDir());
        java.lang.reflect.Method result = CompareTextActivity.class.getDeclaredMethod(
                "onActivityResult", int.class, int.class, Intent.class);
        result.setAccessible(true);
        try {
            instrumentation.runOnMainSync(() -> {
                try {
                    result.invoke(activity, 4201, Activity.RESULT_OK,
                            new Intent().setData(android.net.Uri.fromFile(output)));
                } catch (Exception e) { throw new AssertionError(e); }
            });
            long deadline = System.currentTimeMillis() + 15000;
            while (output.length() == 0 && System.currentTimeMillis() < deadline) Thread.sleep(100);
            assertTrue("Export must write the selected document", output.length() > 0);
            String diff = new String(java.nio.file.Files.readAllBytes(output.toPath()), StandardCharsets.UTF_8);
            assertTrue(diff, diff.startsWith("--- "));
            assertTrue(diff, diff.contains("@@ -1,3 +1,3 @@"));
            assertTrue(diff, diff.contains("-old\n+new\n"));
            assertTrue(diff, diff.contains(" shared\n"));
        } finally {
            output.delete();
        }
    }

    @Test public void exportUsesDocumentPickerEvenWhenMatchesOnlyAreVisible() {
        filter(R.id.action_filter_same, 2);
        AtomicReference<Intent> launched = new AtomicReference<>();
        Instrumentation.ActivityMonitor monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_CREATE_DOCUMENT.equals(intent.getAction())) return null;
                launched.set(intent);
                return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
            }
        };
        instrumentation.addMonitor(monitor);
        try {
            instrumentation.runOnMainSync(() -> assertTrue(activity.onOptionsItemSelected(
                    menu.findItem(R.id.action_export_diff))));
            assertNotNull("Export must launch a system document picker", launched.get());
            assertTrue(launched.get().hasCategory(Intent.CATEGORY_OPENABLE));
            assertEquals("text/plain", launched.get().getType());
            assertTrue(launched.get().getStringExtra(Intent.EXTRA_TITLE).endsWith(".diff"));
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    @Test
    public void recreationRestoresFilterAndScroll() throws Exception {
        Context targetContext = instrumentation.getTargetContext();
        SharedPreferences prefs = targetContext.getSharedPreferences(
                "compare_text_prefs", Context.MODE_PRIVATE);
        Map<String, ?> prefsBefore = new HashMap<>(prefs.getAll());
        AtomicReference<CompareTextActivity> current = new AtomicReference<>();
        File localLeft = null;
        File localRight = null;
        try {
            instrumentation.runOnMainSync(() -> prefs.edit()
                    .putString("view_mode", "UNIFIED")
                    .putBoolean("word_wrap", true)
                    .commit());
            localLeft = File.createTempFile("compare-recreate-left-", ".txt",
                    targetContext.getCacheDir());
            localRight = File.createTempFile("compare-recreate-right-", ".txt",
                    targetContext.getCacheDir());
            // 2400 short lines, every 12th differs -> 2400 unified rows,
            // 200 filtered. The filtered list is taller than the viewport by
            // row count, so row 150 can become the first visible row.
            StringBuilder leftContent = new StringBuilder();
            StringBuilder rightContent = new StringBuilder();
            for (int i = 1; i <= 2400; i++) {
                String leftLine = "line " + i;
                leftContent.append(leftLine).append('\n');
                rightContent.append(i % 12 == 0 ? "CHANGED " + i : leftLine).append('\n');
            }
            try (FileOutputStream out = new FileOutputStream(localLeft)) {
                out.write(leftContent.toString().getBytes(StandardCharsets.UTF_8));
            }
            try (FileOutputStream out = new FileOutputStream(localRight)) {
                out.write(rightContent.toString().getBytes(StandardCharsets.UTF_8));
            }

            // Finish prepare()'s still-running instance first: launching a
            // second CompareTextActivity stacked over it made
            // startActivitySync time out waiting for the main thread to idle.
            // The @After cleanup finishes the (now destroyed) field again,
            // which is a no-op; this test's own instance is finished via
            // `current` in the finally below.
            CompareTextActivity preparedActivity = activity;
            if (preparedActivity != null) {
                instrumentation.runOnMainSync(() -> {
                    if (!preparedActivity.isDestroyed()) preparedActivity.finish();
                });
                instrumentation.waitForIdleSync();
                long destroyDeadline = System.currentTimeMillis() + 15000;
                while (!preparedActivity.isDestroyed()
                        && System.currentTimeMillis() < destroyDeadline) {
                    Thread.sleep(100);
                }
                assertTrue("prepare() activity was not destroyed",
                        preparedActivity.isDestroyed());
                instrumentation.waitForIdleSync();
            }

            CompareTextActivity launched = (CompareTextActivity) instrumentation.startActivitySync(
                    new Intent(targetContext, CompareTextActivity.class)
                            .putExtra("file1", localLeft.getAbsolutePath())
                            .putExtra("file2", localRight.getAbsolutePath())
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            current.set(launched);

            awaitOnMain("comparison was not installed", 30000, () -> {
                CompareTextActivity a = current.get();
                if (a == null) return false;
                View progress = a.findViewById(R.id.text_compare_progress);
                return progress != null && progress.getVisibility() != View.VISIBLE
                        && textAdapterCountOnMain(a) == 2400;
            });

            dispatchTextMenuAction(current, R.id.action_filter_differences);
            awaitOnMain("differences filter was not applied", 30000,
                    () -> textAdapterCountOnMain(current.get()) == 200);

            instrumentation.runOnMainSync(() ->
                    textLayoutManagerOnMain(current.get()).scrollToPositionWithOffset(150, -12));
            awaitOnMain("scroll did not reach filtered row 150", 15000,
                    () -> textLayoutManagerOnMain(current.get()).findFirstVisibleItemPosition() == 150);

            Bundle bundle = new Bundle();
            instrumentation.runOnMainSync(() -> {
                try {
                    java.lang.reflect.Method save = CompareTextActivity.class
                            .getDeclaredMethod("onSaveInstanceState", Bundle.class);
                    save.setAccessible(true);
                    save.invoke(current.get(), bundle);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
            assertEquals("DIFFERENT", bundle.getString("textcmp_filter"));
            assertEquals(150, bundle.getInt("textcmp_scroll_pos", -1));

            recreateTextActivity(current);

            awaitOnMain("recreated activity did not reinstall the filtered list", 30000,
                    () -> textAdapterCountOnMain(current.get()) == 200);
            AtomicReference<Object> restoredFilter = new AtomicReference<>();
            instrumentation.runOnMainSync(() ->
                    restoredFilter.set(textFieldValueOnMain(current.get(), "filterMode")));
            assertEquals(io.github.abdurazaaqmohammed.domain.compare.core.LineFilterMode.DIFFERENT, restoredFilter.get());
            awaitOnMain("recreated activity did not restore scroll row 150", 15000,
                    () -> textLayoutManagerOnMain(current.get()).findFirstVisibleItemPosition() == 150);

            dispatchTextMenuAction(current, R.id.action_filter_all);
            awaitOnMain("filter did not clear after recreation", 30000,
                    () -> textAdapterCountOnMain(current.get()) == 2400);
        } finally {
            CompareTextActivity toFinish = current.get();
            if (toFinish != null) {
                try {
                    instrumentation.runOnMainSync(() -> {
                        if (!toFinish.isDestroyed()) toFinish.finish();
                    });
                } catch (Exception ignored) {
                }
            }
            instrumentation.runOnMainSync(() -> restorePrefs(prefs, prefsBefore));
            if (localLeft != null) localLeft.delete();
            if (localRight != null) localRight.delete();
        }
    }

    // Must run on the main thread.
    private Object textFieldValueOnMain(CompareTextActivity target, String name) {
        try {
            java.lang.reflect.Field field = CompareTextActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    // Must run on the main thread.
    private RecyclerView textDiffListOnMain(CompareTextActivity target) {
        return (RecyclerView) textFieldValueOnMain(target, "diffListView");
    }

    // Must run on the main thread.
    private LinearLayoutManager textLayoutManagerOnMain(CompareTextActivity target) {
        return (LinearLayoutManager) textDiffListOnMain(target).getLayoutManager();
    }

    // Must run on the main thread.
    private int textAdapterCountOnMain(CompareTextActivity target) {
        RecyclerView list = textDiffListOnMain(target);
        return list == null || list.getAdapter() == null ? -1 : list.getAdapter().getItemCount();
    }

    private void awaitOnMain(String message, long timeoutMs, Supplier<Boolean> condition)
            throws InterruptedException {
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
    private Menu buildTextMenuOnMain(CompareTextActivity target) {
        Menu menu = new PopupMenu(target,
                target.findViewById(R.id.compare_text_toolbar)).getMenu();
        target.onCreateOptionsMenu(menu);
        return menu;
    }

    private void dispatchTextMenuAction(
            AtomicReference<CompareTextActivity> current, int itemId) {
        instrumentation.runOnMainSync(() -> {
            CompareTextActivity target = current.get();
            assertNotNull(target);
            MenuItem item = buildTextMenuOnMain(target).findItem(itemId);
            assertNotNull("menu item missing: " + itemId, item);
            assertTrue(target.onOptionsItemSelected(item));
        });
    }

    private void recreateTextActivity(AtomicReference<CompareTextActivity> current) {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                CompareTextActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(() -> current.get().recreate());
            Activity restored = monitor.waitForActivityWithTimeout(15000);
            instrumentation.removeMonitor(monitor);
            assertNotNull("recreated activity was not launched", restored);
            current.set((CompareTextActivity) restored);
            instrumentation.waitForIdleSync();
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private static void restorePrefs(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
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

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void jumpDialogValidationAndDismiss() throws Exception {
        Context context = instrumentation.getTargetContext();
        String title = context.getString(R.string.jump_to_line);
        instrumentation.runOnMainSync(() -> assertTrue(activity.onOptionsItemSelected(
                menu.findItem(R.id.action_diff_jump))));
        instrumentation.waitForIdleSync();

        View dialog = pollDialogByTitle(title, 30_000);
        assertNotNull("Jump-to-line dialog shown", dialog);

        List<TextInputLayout> fields = findAll(dialog, TextInputLayout.class);
        assertEquals("Exactly one outlined jump field", 1, fields.size());
        TextInputLayout field = fields.get(0);

        AtomicReference<TextInputEditText> inputRef = new AtomicReference<>();
        AtomicReference<String> placeholderRef = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
            assertEquals(context.getString(R.string.enter_line_to_jump_to),
                    field.getHint().toString());
            assertNotNull("Jump field has an edit text", field.getEditText());
            TextInputEditText input = (TextInputEditText) field.getEditText();
            inputRef.set(input);
            assertEquals(InputType.TYPE_CLASS_NUMBER,
                    input.getInputType() & InputType.TYPE_MASK_CLASS);
            placeholderRef.set(field.getPlaceholderText() == null ? null
                    : field.getPlaceholderText().toString());
        });
        assertNotNull("Jump input captured", inputRef.get());
        TextInputEditText input = inputRef.get();
        String placeholder = placeholderRef.get();
        assertNotNull("Range placeholder present", placeholder);
        assertTrue("Placeholder is a range hint: " + placeholder,
                placeholder.startsWith("1\u2026"));
        int lines = Integer.parseInt(placeholder.substring(placeholder.indexOf('\u2026') + 1));
        assertTrue("Placeholder line count >= 1: " + placeholder, lines >= 1);

        // Empty input: keep-open inline error.
        clickButton(dialog, android.R.id.button1);
        assertNotNull("Dialog stays open on empty input", pollDialogByTitle(title, 2_000));
        assertEquals(context.getString(R.string.enter_line_to_jump_to), fieldError(field));

        // Out-of-range input: keep-open inline error.
        instrumentation.runOnMainSync(() -> input.setText("999999"));
        clickButton(dialog, android.R.id.button1);
        assertNotNull("Dialog stays open on out-of-range input", pollDialogByTitle(title, 2_000));
        assertEquals(context.getString(R.string.value_is_out_of_range), fieldError(field));

        // Valid line within the advertised range: dismisses.
        String valid = lines >= 2 ? "2" : "1";
        instrumentation.runOnMainSync(() -> input.setText(valid));
        clickButton(dialog, android.R.id.button1);
        instrumentation.waitForIdleSync();
        assertNull("Jump dialog dismissed after valid line", pollDialogByTitle(title, 0));
    }

    private String fieldError(TextInputLayout field) {
        AtomicReference<String> error = new AtomicReference<>();
        instrumentation.runOnMainSync(() ->
                error.set(field.getError() == null ? null : field.getError().toString()));
        return error.get();
    }

    private View pollDialogByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static <T extends View> List<T> findAll(View view, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(view, type, out);
        return out;
    }

    private static <T extends View> void collect(View view, Class<T> type, List<T> out) {
        if (type.isInstance(view)) out.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), type, out);
            }
        }
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }
}
