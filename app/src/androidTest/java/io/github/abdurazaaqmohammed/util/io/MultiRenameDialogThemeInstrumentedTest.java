package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/** Exercises the real multi-rename dialogs and worker against isolated cache files. */
@SdkSuppress(minSdkVersion = 30)
public class MultiRenameDialogThemeInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private File testDirectory;
    private File firstFile;
    private File secondFile;
    private View formRoot;
    private View previewRoot;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        defaultsBefore = new HashMap<>(defaults().getAll());
        packsBefore = new HashMap<>(packPrefs().getAll());
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            assertTrue(defaults().edit().remove(ThemeRegistry.ACCENT_PREF_KEY)
                    .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY).commit());
        });
    }

    @After public void tearDown() throws Exception {
        try {
            closeHost();
        } finally {
            deleteTestDirectory();
            if (defaultsBefore != null) {
                restore(defaults(), defaultsBefore);
                restore(packPrefs(), packsBefore);
                ThemePacks.invalidateCachedSnapshot();
                instrumentation.runOnMainSync(() -> ThemeRegistry.reload(context));
            }
        }
    }

    @Test public void themedControlsPreviewCancelAndConfirmedRename() throws Exception {
        String[][] themes = {
                {"light", BuiltInThemes.LIGHT_ID},
                {"dark", BuiltInThemes.DARK_ID},
                {"black", BuiltInThemes.BLACK_ID}
        };
        for (String[] theme : themes) {
            createFiles(theme[0]);
            openHost(theme[1]);

            showForm();
            assertThemedFormControls();
            fillForm("{P}-copy{S}");
            showPreview();
            assertPreviewRows("beta-one-copy.txt", "beta-two-copy.txt");
            cancelPreview();
            assertOriginalFilesUnchanged();
            cancelForm();

            showForm();
            assertThemedFormControls();
            fillForm("{P}-renamed{S}");
            confirmRename();
            awaitFilesRenamed("beta-one-renamed.txt", "beta-two-renamed.txt");
            cancelForm();
            assertFileContents(new File(testDirectory, "beta-one-renamed.txt"), "first contents");
            assertFileContents(new File(testDirectory, "beta-two-renamed.txt"), "second contents");
            closeHost();
            deleteTestDirectory();
        }
    }

    private void createFiles(String theme) throws Exception {
        testDirectory = new File(context.getCacheDir(),
                "multi_rename_" + theme + "_" + UUID.randomUUID());
        assertTrue("Create isolated test directory", testDirectory.mkdir());
        firstFile = new File(testDirectory, "alpha-one.txt");
        secondFile = new File(testDirectory, "alpha-two.txt");
        write(firstFile, "first contents");
        write(secondFile, "second contents");
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        activity = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .putExtra("locatePath", testDirectory.getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        await(() -> activity.pane1Folder != null
                        && testDirectory.getAbsolutePath().equals(activity.pane1Folder.getAbsolutePath()),
                "MainActivity opens the isolated test directory");
        settle();
    }

    private void showForm() throws Exception {
        Set<Integer> selected = new HashSet<>(Arrays.asList(2, 1));
        Object[] values = {new File(testDirectory, ".."), firstFile, secondFile};
        instrumentation.runOnMainSync(() -> RenameUtil.showMultiRenameDialog(
                activity, selected, false, values, true, null));
        await(() -> (formRoot = findWindowContaining(R.id.rename_pattern_input)) != null,
                "Multi-rename form appears");
        settle();
    }

    private void assertThemedFormControls() throws Exception {
        instrumentation.runOnMainSync(() -> {
            List<TextInputLayout> fields = all(formRoot, TextInputLayout.class);
            assertEquals("Pattern, find, and replace use outlined fields", 3, fields.size());
            assertEquals(3, all(formRoot, TextInputEditText.class).size());
            assertEquals("No framework text editors", 3, all(formRoot, EditText.class).size());
            for (TextInputLayout field : fields) {
                assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
                assertEquals(MaterialColors.getColor(field,
                                com.google.android.material.R.attr.colorOnSurface),
                        field.getEditText().getCurrentTextColor());
            }

            List<CheckBox> checks = all(formRoot, CheckBox.class);
            assertEquals("Regex, case, and natural-order options are Material checkboxes", 3, checks.size());
            for (CheckBox check : checks) {
                assertTrue(check instanceof MaterialCheckBox);
                assertEquals(MaterialColors.getColor(check,
                                com.google.android.material.R.attr.colorOnSurface),
                        check.getCurrentTextColor());
            }
            View naturalSort = formRoot.findViewById(R.id.natural_sort_checkbox);
            assertNotNull("Natural numeric order option is present", naturalSort);
            assertTrue("Natural numeric order is enabled by default",
                    ((CheckBox) naturalSort).isChecked());
            int[] tokenButtonIds = {
                    R.id.btn_insert_empty,
                    R.id.btn_insert_prefix,
                    R.id.btn_insert_suffix,
                    R.id.btn_insert_number,
                    R.id.btn_insert_padded_number
            };
            for (int id : tokenButtonIds) {
                View tokenButton = formRoot.findViewById(id);
                assertNotNull("Token button is present: " + id, tokenButton);
                assertTrue("Token button is Material: " + id, tokenButton instanceof MaterialButton);
            }
        });
    }

    private void fillForm(String pattern) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ((TextInputEditText) formRoot.findViewById(R.id.rename_pattern_input)).setText(pattern);
            ((TextInputEditText) formRoot.findViewById(R.id.find_input)).setText("alpha");
            ((TextInputEditText) formRoot.findViewById(R.id.replace_input)).setText("beta");
        });
        settle();
    }

    private void showPreview() throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertTrue(formRoot.findViewById(android.R.id.button3).performClick());
        });
        await(() -> (previewRoot = findWindowWithTitle(context.getString(R.string.rename_preview))) != null,
                "Rename preview appears");
        settle();
    }

    private void assertPreviewRows(String firstName, String secondName) throws Exception {
        instrumentation.runOnMainSync(() -> {
            List<ListView> lists = all(previewRoot, ListView.class);
            assertEquals("Preview uses one list", 1, lists.size());
            ListView list = lists.get(0);
            assertNotNull(list.getAdapter());
            assertEquals("Every selected file is staged", 2, list.getAdapter().getCount());
            assertPreviewRow(list, 0, "alpha-one.txt", firstName);
            assertPreviewRow(list, 1, "alpha-two.txt", secondName);
        });
    }

    private void assertPreviewRow(ListView list, int index, String oldName, String newName) {
        View row = list.getAdapter().getView(index, null, list);
        assertEquals(oldName, ((TextView) row.findViewById(R.id.preview_old)).getText().toString());
        assertEquals(context.getString(R.string.newName, newName),
                ((TextView) row.findViewById(R.id.preview_new)).getText().toString());
    }

    private void cancelPreview() throws Exception {
        View closing = previewRoot;
        instrumentation.runOnMainSync(() ->
                assertTrue(closing.findViewById(android.R.id.button2).performClick()));
        await(() -> !closing.isAttachedToWindow(), "Preview cancellation dismisses the preview");
        assertNotNull("The original form remains open", formRoot);
    }

    private void assertOriginalFilesUnchanged() throws Exception {
        assertTrue("Preview leaves the first source in place", firstFile.isFile());
        assertTrue("Preview leaves the second source in place", secondFile.isFile());
        assertFileContents(firstFile, "first contents");
        assertFileContents(secondFile, "second contents");
        assertFalse(new File(testDirectory, "beta-one-copy.txt").exists());
        assertFalse(new File(testDirectory, "beta-two-copy.txt").exists());
        assertNoRenameTemporaryFiles();
    }

    private void cancelForm() throws Exception {
        View closing = formRoot;
        instrumentation.runOnMainSync(() ->
                assertTrue(closing.findViewById(android.R.id.button2).performClick()));
        await(() -> !closing.isAttachedToWindow(), "Form cancellation dismisses the form");
        formRoot = null;
    }

    private void confirmRename() throws Exception {
        instrumentation.runOnMainSync(() ->
                assertTrue(formRoot.findViewById(android.R.id.button1).performClick()));
        // RenameUtil's custom positive action starts the worker and leaves this
        // dialog open; the test closes it after verifying the async result.
    }

    private void awaitFilesRenamed(String firstName, String secondName) throws Exception {
        File firstOutput = new File(testDirectory, firstName);
        File secondOutput = new File(testDirectory, secondName);
        await(() -> firstOutput.isFile() && secondOutput.isFile()
                        && !firstFile.exists() && !secondFile.exists(),
                "Confirmed rename finishes its asynchronous file operation");
        settle();
        assertNoRenameTemporaryFiles();
    }

    private void assertNoRenameTemporaryFiles() {
        File[] children = testDirectory.listFiles();
        assertNotNull(children);
        for (File child : children) {
            assertFalse("Rename worker cleans up its staging names",
                    child.getName().startsWith("__MP_RENAME_TMP_"));
        }
    }

    private View findWindowContaining(int viewId) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root != activity.getWindow().getDecorView() && root.isShown()
                    && root.isAttachedToWindow() && root.findViewById(android.R.id.button1) != null
                    && root.findViewById(viewId) != null) return root;
        }
        return null;
    }

    private View findWindowWithTitle(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root == activity.getWindow().getDecorView() || !root.isShown()
                    || !root.isAttachedToWindow() || root.findViewById(android.R.id.button1) == null) continue;
            for (TextView text : all(root, TextView.class)) {
                if (title.contentEquals(text.getText())) return root;
            }
        }
        return null;
    }

    private void await(Condition condition, String message) throws Exception {
        long deadline = SystemClock.uptimeMillis() + TimeUnit.SECONDS.toMillis(15);
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.waitForIdleSync();
            AtomicBoolean matched = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> matched.set(condition.matches()));
            if (matched.get()) return;
            SystemClock.sleep(50);
        }
        fail(message);
    }

    private void settle() throws Exception {
        instrumentation.waitForIdleSync();
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> {
            View root = previewRoot != null && previewRoot.isAttachedToWindow() ? previewRoot
                    : formRoot != null && formRoot.isAttachedToWindow() ? formRoot
                    : activity.getWindow().getDecorView();
            root.postOnAnimation(() -> root.postOnAnimation(frames::countDown));
        });
        assertTrue("MainActivity and dialog frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.getUiAutomation().waitForIdle(200, 5000);
    }

    private void closeHost() throws Exception {
        if (activity == null) return;
        Activity closing = activity;
        CountDownLatch destroyed = new CountDownLatch(1);
        ActivityLifecycleCallback callback = (changed, stage) -> {
            if (changed == closing && stage == Stage.DESTROYED) destroyed.countDown();
        };
        instrumentation.runOnMainSync(() -> {
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
            dismissAttachedDialog(previewRoot);
            dismissAttachedDialog(formRoot);
            if (closing.isDestroyed()) destroyed.countDown();
            else if (!closing.isFinishing()) closing.finish();
        });
        try {
            assertTrue("MainActivity is destroyed before restoring theme preferences",
                    destroyed.await(10, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
            activity = null;
            formRoot = null;
            previewRoot = null;
        } finally {
            instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance()
                    .removeLifecycleCallback(callback));
        }
    }

    private static void dismissAttachedDialog(View root) {
        if (root == null || !root.isAttachedToWindow()) return;
        View cancel = root.findViewById(android.R.id.button2);
        if (cancel != null) cancel.performClick();
    }

    private void deleteTestDirectory() {
        if (testDirectory == null) return;
        File cache = context.getCacheDir();
        if (cache.equals(testDirectory.getParentFile())) deleteTree(testDirectory);
        testDirectory = null;
        firstFile = null;
        secondFile = null;
    }

    private void deleteTree(File target) {
        File[] children = target.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        assertTrue("Remove test-owned cache file " + target.getName(), !target.exists() || target.delete());
    }

    private static void write(File file, String value) throws Exception {
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void assertFileContents(File file, String expected) throws Exception {
        byte[] contents = java.nio.file.Files.readAllBytes(file.toPath());
        assertEquals(expected, new String(contents, StandardCharsets.UTF_8));
    }

    private SharedPreferences defaults() {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    private SharedPreferences packPrefs() {
        return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
    }

    @SuppressWarnings("unchecked")
    private static void restore(SharedPreferences preferences, Map<String, ?> values) {
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Float) editor.putFloat(key, (Float) value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Set) editor.putStringSet(key, new HashSet<>((Set<String>) value));
        }
        assertTrue("Preferences are restored", editor.commit());
    }

    private static <T extends View> List<T> all(View view, Class<T> type) {
        List<T> matches = new ArrayList<>();
        if (type.isInstance(view)) matches.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                matches.addAll(all(group.getChildAt(i), type));
            }
        }
        return matches;
    }

    private interface Condition {
        boolean matches();
    }
}
