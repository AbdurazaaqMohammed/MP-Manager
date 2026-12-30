package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;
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
import java.lang.reflect.Field;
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

    @Test public void nonAdjacentDragMatchesPreviewAndDirectRenameInBothDirections() throws Exception {
        for (boolean down : new boolean[]{true, false}) {
            File[] sources = createOrderFiles("drag_" + down, "a.txt", "b.txt", "c.txt", "d.txt");
            openHost(BuiltInThemes.LIGHT_ID);
            showForm(sources);
            setPattern("{0}{S}");
            moveRow(down ? 0 : 2, down ? 2 : 0);
            int[] order = down ? new int[]{1, 2, 0, 3} : new int[]{2, 0, 1, 3};
            assertOrder(sources, order);
            showPreview();
            assertNumberedPreview(sources, order);
            cancelPreview();
            assertSourcesUnchanged(sources);
            confirmRename();
            awaitNumberedRename(sources, order);
            cancelForm();
            closeHost();
            deleteTestDirectory();
        }
    }

    @Test public void previewConfirmationUsesCapturedNonAdjacentOrder() throws Exception {
        File[] sources = createOrderFiles("preview_order", "a.txt", "b.txt", "c.txt", "d.txt");
        openHost(BuiltInThemes.LIGHT_ID);
        showForm(sources);
        setPattern("{0}{S}");
        moveRow(0, 2);
        int[] capturedOrder = {1, 2, 0, 3};
        showPreview();
        assertNumberedPreview(sources, capturedOrder);
        assertSourcesUnchanged(sources);
        // A preview owns its plan even if the underlying draft changes later.
        moveRow(2, 0);
        setPattern("changed-{0}{S}");
        assertNumberedPreview(sources, capturedOrder);
        instrumentation.runOnMainSync(() ->
                assertTrue(previewRoot.findViewById(android.R.id.button1).performClick()));
        awaitNumberedRename(sources, capturedOrder);
        cancelForm();
    }

    @Test public void naturalSortTogglePreviewAndExecution() throws Exception {
        File[] sources = createOrderFiles("natural_sort",
                "file10.txt", "file2.txt", "file1.txt", "file20.txt");
        openHost(BuiltInThemes.LIGHT_ID);
        showForm(sources);
        setPattern("{0}{S}");
        // Natural order is on by default: file1 < file2 < file10 < file20.
        int[] natural = {2, 1, 0, 3};
        assertOrder(sources, natural);
        // Unchecking restores the pre-sort selection order.
        toggleNaturalSort();
        assertOrder(sources, new int[]{0, 1, 2, 3});
        // Re-checking re-sorts and captures that as the restore point.
        toggleNaturalSort();
        assertOrder(sources, natural);

        showPreview();
        assertNumberedPreview(sources, natural);
        cancelPreview();
        assertSourcesUnchanged(sources);
        confirmRename();
        awaitNumberedRename(sources, natural);
        cancelForm();
    }

    private void toggleNaturalSort() throws Exception {
        instrumentation.runOnMainSync(() -> {
            View naturalSort = formRoot.findViewById(R.id.natural_sort_checkbox);
            assertNotNull("Natural sort checkbox present", naturalSort);
            android.widget.CompoundButton check =
                    (android.widget.CompoundButton) naturalSort;
            check.setChecked(!check.isChecked());
        });
        settle();
    }

    @Test public void accessibleMovesAndKeyboardMenuRespectBoundariesAndCancelPreservesBytes() throws Exception {
        File[] sources = createOrderFiles("accessible_order", "a.txt", "b.txt", "c.txt", "d.txt");
        openHost(BuiltInThemes.LIGHT_ID);
        showForm(sources);
        setPattern("{0}{S}");
        assertMoveActions(0, false, true);
        assertMoveActions(1, true, true);
        assertMoveActions(3, true, false);
        scrollToRow(0);
        instrumentation.runOnMainSync(() -> {
            assertFalse(handle(0).performAccessibilityAction(R.id.rename_order_move_up, null));
            assertTrue(handle(0).performAccessibilityAction(R.id.rename_order_move_down, null));
        });
        settle();
        assertOrder(sources, new int[]{1, 0, 2, 3});
        assertMoveActions(0, false, true);
        assertMoveActions(1, true, true);
        instrumentation.runOnMainSync(() ->
                assertTrue(handle(1).performAccessibilityAction(R.id.rename_order_move_up, null)));
        settle();
        assertOrder(sources, new int[]{0, 1, 2, 3});

        scrollToRow(0);
        instrumentation.runOnMainSync(() -> assertTrue(handle(0).requestFocusFromTouch()));
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);
        await(() -> findMoveMenu() != null, "Keyboard activation opens move actions");
        instrumentation.runOnMainSync(() -> {
            ListView menu = findMoveMenu();
            assertFalse("Move up is disabled at the start",
                    ((android.view.MenuItem) menu.getAdapter().getItem(0)).isEnabled());
            assertTrue("Move down is enabled at the start",
                    ((android.view.MenuItem) menu.getAdapter().getItem(1)).isEnabled());
            menu.requestFocus();
            menu.setSelection(1);
        });
        settle();
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);
        await(() -> findMoveMenu() == null, "Keyboard selection dismisses the move menu");
        settle();
        assertOrder(sources, new int[]{1, 0, 2, 3});

        scrollToRow(3);
        instrumentation.runOnMainSync(() -> {
            assertFalse(handle(3).performAccessibilityAction(R.id.rename_order_move_down, null));
            assertTrue(handle(3).requestFocusFromTouch());
        });
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);
        await(() -> findMoveMenu() != null, "Last row opens its keyboard menu");
        instrumentation.runOnMainSync(() -> {
            ListView menu = findMoveMenu();
            assertTrue("Move up is enabled at the end",
                    ((android.view.MenuItem) menu.getAdapter().getItem(0)).isEnabled());
            assertFalse("Move down is disabled at the end",
                    ((android.view.MenuItem) menu.getAdapter().getItem(1)).isEnabled());
        });
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        await(() -> findMoveMenu() == null, "Back closes the move menu");
        moveRow(0, 2);
        showPreview();
        assertNumberedPreview(sources, new int[]{0, 2, 1, 3});
        cancelPreview();
        cancelForm();
        assertSourcesUnchanged(sources);
        showForm(sources);
        assertOrder(sources, new int[]{0, 1, 2, 3});
        cancelForm();
        showForm(sources[0]);
        scrollToRow(0);
        instrumentation.runOnMainSync(() -> assertFalse("One item cannot be moved", handle(0).isEnabled()));
        assertMoveActions(0, false, false);
        cancelForm();
        assertSourcesUnchanged(sources);
    }

    @Test public void constantNameCannotOverwriteAnUnchangedSourceInEitherOrder() throws Exception {
        for (boolean reversed : new boolean[]{false, true}) {
            File[] sources = createOrderFiles("noop_" + reversed, "a.txt", "b.txt");
            openHost(BuiltInThemes.LIGHT_ID);
            showForm(sources);
            if (reversed) moveRow(0, 1);
            setPattern("b.txt");
            showPreview();
            instrumentation.runOnMainSync(() -> {
                ListView list = all(previewRoot, ListView.class).get(0);
                assertEquals(2, list.getAdapter().getCount());
                assertPreviewRow(list, reversed ? 1 : 0, "a.txt", "b.txt (1)");
                View unchanged = list.getAdapter().getView(reversed ? 0 : 1, null, list);
                assertEquals("b.txt", ((TextView) unchanged.findViewById(R.id.preview_old)).getText().toString());
                assertEquals(context.getString(R.string.x_unchanged, "b.txt"),
                        ((TextView) unchanged.findViewById(R.id.preview_new)).getText().toString());
            });
            assertSourcesUnchanged(sources);
            if (reversed) {
                instrumentation.runOnMainSync(() ->
                        assertTrue(previewRoot.findViewById(android.R.id.button1).performClick()));
            } else {
                cancelPreview();
                confirmRename();
            }
            File renamed = new File(testDirectory, "b.txt (1)");
            await(() -> renamed.isFile() && !sources[0].exists(), "Constant-name rename finishes");
            settle();
            assertArrayEquals("Renamed source retains every byte", orderBytes(0),
                    java.nio.file.Files.readAllBytes(renamed.toPath()));
            assertArrayEquals("Unchanged destination retains every byte", orderBytes(1),
                    java.nio.file.Files.readAllBytes(sources[1].toPath()));
            assertDirectoryNames("b.txt", "b.txt (1)");
            assertNoRenameTemporaryFiles();
            cancelForm();
            closeHost();
            deleteTestDirectory();
        }
    }

    private File[] createOrderFiles(String tag, String... names) throws Exception {
        testDirectory = new File(context.getCacheDir(), "multi_rename_" + tag + "_" + UUID.randomUUID());
        assertTrue("Create isolated order fixture", testDirectory.mkdir());
        File[] sources = new File[names.length];
        for (int i = 0; i < names.length; i++) {
            sources[i] = new File(testDirectory, names[i]);
            try (FileOutputStream output = new FileOutputStream(sources[i])) {
                output.write(orderBytes(i));
            }
        }
        return sources;
    }

    private static byte[] orderBytes(int index) {
        return new byte[]{0, (byte) index, (byte) 0xff, (byte) 0x80, 42, 10};
    }

    private void setPattern(String pattern) throws Exception {
        instrumentation.runOnMainSync(() ->
                ((TextInputEditText) formRoot.findViewById(R.id.rename_pattern_input)).setText(pattern));
        settle();
    }

    private RecyclerView orderList() { return formRoot.findViewById(R.id.rename_order_list); }

    private void scrollToRow(int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            RecyclerView list = orderList();
            list.requestRectangleOnScreen(new android.graphics.Rect(0, 0, list.getWidth(), list.getHeight()), true);
            list.scrollToPosition(position);
        });
        settle();
        instrumentation.runOnMainSync(() ->
                assertNotNull("Requested order row is bound", orderList().findViewHolderForAdapterPosition(position)));
    }

    private View handle(int position) {
        RecyclerView.ViewHolder holder = orderList().findViewHolderForAdapterPosition(position);
        assertNotNull("Order row is bound: " + position, holder);
        return holder.itemView.findViewById(R.id.rename_order_handle);
    }

    private void moveRow(int from, int to) throws Exception {
        // Invoke the attached helper's real callback with nonadjacent holders;
        // pointer drags may generate intermediate adjacent callbacks instead.
        scrollToRow(0);
        Field callbackField = ItemTouchHelper.class.getDeclaredField("mCallback");
        callbackField.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            RecyclerView list = orderList();
            ItemTouchHelper helper = null;
            for (int i = 0; i < list.getItemDecorationCount(); i++) {
                if (list.getItemDecorationAt(i) instanceof ItemTouchHelper itemTouchHelper) helper = itemTouchHelper;
            }
            assertNotNull("Real drag helper is attached", helper);
            RecyclerView.ViewHolder source = list.findViewHolderForAdapterPosition(from);
            RecyclerView.ViewHolder target = list.findViewHolderForAdapterPosition(to);
            assertNotNull(source);
            assertNotNull(target);
            try {
                ItemTouchHelper.Callback callback = (ItemTouchHelper.Callback) callbackField.get(helper);
                assertTrue("Nonadjacent drag is accepted", callback.onMove(list, source, target));
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        });
        settle();
    }

    private void assertOrder(File[] sources, int[] indices) throws Exception {
        instrumentation.runOnMainSync(() -> assertEquals(indices.length, orderList().getAdapter().getItemCount()));
        for (int position = 0; position < indices.length; position++) {
            int index = position;
            scrollToRow(index);
            instrumentation.runOnMainSync(() -> {
                View row = orderList().findViewHolderForAdapterPosition(index).itemView;
                assertEquals(sources[indices[index]].getName(),
                        ((TextView) row.findViewById(R.id.rename_order_name)).getText().toString());
                assertEquals("Visible numbering is rebound", String.valueOf(index + 1),
                        ((TextView) row.findViewById(R.id.rename_order_position)).getText().toString());
            });
        }
    }

    private void assertNumberedPreview(File[] sources, int[] indices) {
        instrumentation.runOnMainSync(() -> {
            ListView list = all(previewRoot, ListView.class).get(0);
            assertEquals(indices.length, list.getAdapter().getCount());
            for (int i = 0; i < indices.length; i++) assertPreviewRow(list, i, sources[indices[i]].getName(), i + ".txt");
        });
    }

    private void assertSourcesUnchanged(File[] sources) throws Exception {
        String[] names = new String[sources.length];
        for (int i = 0; i < sources.length; i++) {
            names[i] = sources[i].getName();
            assertArrayEquals("Draft and cancel preserve source bytes: " + names[i], orderBytes(i),
                    java.nio.file.Files.readAllBytes(sources[i].toPath()));
        }
        assertDirectoryNames(names);
        assertNoRenameTemporaryFiles();
    }

    private void awaitNumberedRename(File[] sources, int[] indices) throws Exception {
        await(() -> {
            for (int i = 0; i < indices.length; i++) {
                if (sources[i].exists() || !new File(testDirectory, i + ".txt").isFile()) return false;
            }
            return true;
        }, "Numbered rename completes");
        settle();
        String[] names = new String[indices.length];
        for (int i = 0; i < indices.length; i++) {
            names[i] = i + ".txt";
            assertArrayEquals("Numbering follows the staged source order", orderBytes(indices[i]),
                    java.nio.file.Files.readAllBytes(new File(testDirectory, names[i]).toPath()));
        }
        assertDirectoryNames(names);
        assertNoRenameTemporaryFiles();
    }

    private void assertDirectoryNames(String... expected) {
        String[] names = testDirectory.list();
        assertNotNull(names);
        assertEquals("Only expected files remain", new HashSet<>(Arrays.asList(expected)),
                new HashSet<>(Arrays.asList(names)));
    }

    private void assertMoveActions(int position, boolean up, boolean down) throws Exception {
        scrollToRow(position);
        instrumentation.runOnMainSync(() -> {
            View handle = handle(position);
            int minTarget = Math.round(48 * handle.getResources().getDisplayMetrics().density);
            assertTrue("Handle is at least 48dp wide", handle.getWidth() >= minTarget);
            assertTrue("Handle is at least 48dp tall", handle.getHeight() >= minTarget);
            assertTrue("Handle is keyboard focusable", handle.isFocusable());
            AccessibilityNodeInfo node = handle.createAccessibilityNodeInfo();
            TextView name = orderList().findViewHolderForAdapterPosition(position).itemView
                    .findViewById(R.id.rename_order_name);
            assertEquals("Handle describes the current item and position", context.getString(
                    R.string.batch_rename_reorder_item, name.getText(), position + 1,
                    orderList().getAdapter().getItemCount()), node.getContentDescription());
            assertEquals(up, hasAction(node, R.id.rename_order_move_up, R.string.plugin_move_up));
            assertEquals(down, hasAction(node, R.id.rename_order_move_down, R.string.plugin_move_down));
        });
    }

    private boolean hasAction(AccessibilityNodeInfo node, int id, int label) {
        for (AccessibilityNodeInfo.AccessibilityAction action : node.getActionList()) {
            if (action.getId() == id) {
                assertEquals("Accessible action uses its localized label", context.getString(label), action.getLabel());
                return true;
            }
        }
        return false;
    }

    private ListView findMoveMenu() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (!root.isAttachedToWindow() || !root.isShown()) continue;
            for (ListView list : all(root, ListView.class)) {
                if (list.isShown() && list.getAdapter() != null && list.getAdapter().getCount() == 2
                        && list.getAdapter().getItem(0) instanceof android.view.MenuItem first
                        && first.getItemId() == R.id.rename_order_move_up) return list;
            }
        }
        return null;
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
        showForm(firstFile, secondFile);
    }

    private void showForm(File... files) throws Exception {
        Set<Integer> selected = new HashSet<>();
        Object[] values = new Object[files.length + 1];
        values[0] = new File(testDirectory, "..");
        for (int i = 0; i < files.length; i++) {
            values[i + 1] = files[i];
            selected.add(i + 1);
        }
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
