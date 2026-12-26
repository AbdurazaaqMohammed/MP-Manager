package io.github.abdurazaaqmohammed.feature.sqlite;

import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * SQLite row-form editor (§8.154, #162 row-form residue): builder-context
 * construction with MpFields outlined fields and Material null checkboxes.
 * Drives the real viewer on a fixture database: add-row via the toolbar
 * button (fill name/note, save, write back, verify in DB), then edit-row
 * via cell long-press menu (note reseeded, changed, saved, verified).
 */
@SdkSuppress(minSdkVersion = 29)
public class SqliteRowFormInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SqliteViewerActivity host;
    private File fixture;
    private File fixtureDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixtureDir = new File(context.getCacheDir(), "sqlite-row-form-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "people.db");
        if (fixture.exists()) fixture.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(fixture, null);
        db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT, note TEXT)");
        db.execSQL("INSERT INTO people (id, name, note) VALUES (1, 'ada', 'hello')");
        db.close();

        Intent intent = new Intent(context, SqliteViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(SqliteViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteViewerActivity.EXTRA_ENCRYPTED, false);
        host = (SqliteViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (fixtureDir != null && fixtureDir.exists()) {
            File[] files = fixtureDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            fixtureDir.delete();
        }
    }

    @Test public void addAndEditRowThroughMigratedForm() throws Exception {
        // --- Add row ---
        View addButton = pollByContentDescription(
                context.getString(R.string.sqlite_add_row), 30_000);
        assertNotNull("Add-row button present", addButton);
        instrumentation.runOnMainSync(addButton::performClick);
        instrumentation.waitForIdleSync();

        View dialog = pollDialog(context.getString(R.string.sqlite_add_row), 30_000);
        assertNotNull("Add-row dialog shown", dialog);

        TextInputLayout nameField = fieldForColumn(dialog, "name");
        TextInputLayout noteField = fieldForColumn(dialog, "note");
        assertNotNull("Name field present", nameField);
        assertNotNull("Note field present", noteField);
        assertEquals("Note field outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE,
                noteField.getBoxBackgroundMode());

        MaterialCheckBox noteNullBox = findNullBox(dialog, "note");
        assertNotNull("Note null checkbox present", noteNullBox);
        assertEquals("Null checkbox label",
                context.getString(R.string.sqlite_null_checkbox),
                noteNullBox.getText().toString());
        int min48 = Math.round(48 * host.getResources().getDisplayMetrics().density);
        pollHeightAtLeast(noteNullBox, min48, 10_000);

        instrumentation.runOnMainSync(() -> {
            nameField.getEditText().setText("linus");
            noteField.getEditText().setText("from-row-form");
        });
        clickButton(dialog, android.R.id.button1);
        assertTrue("Add-row dialog dismissed on save",
                pollDialog(context.getString(R.string.sqlite_add_row), 5_000) == null);
        clickSaveButton();
        pollDatabaseRow("linus", "from-row-form", 30_000);

        // --- Edit row via long-press menu ---
        TextView noteCell = pollTextView("from-row-form", 30_000);
        assertNotNull("Inserted note cell rendered", noteCell);
        instrumentation.runOnMainSync(() -> noteCell.performLongClick());
        instrumentation.waitForIdleSync();
        View menu = pollWindowContaining(
                context.getString(R.string.sqlite_edit_row), 15_000);
        assertNotNull("Row menu shown", menu);
        ListView menuList = find(menu, ListView.class);
        assertNotNull("Row menu list present", menuList);
        instrumentation.runOnMainSync(() -> menuList.performItemClick(
                menuList.getAdapter().getView(0, null, menuList), 0,
                menuList.getAdapter().getItemId(0)));
        instrumentation.waitForIdleSync();

        View editDialog = pollDialog(context.getString(R.string.sqlite_edit_row), 30_000);
        assertNotNull("Edit-row dialog shown", editDialog);
        TextInputLayout editNoteField = fieldForColumn(editDialog, "note");
        assertNotNull("Edit note field present", editNoteField);
        assertEquals("Edit note seeded from cell", "from-row-form",
                editNoteField.getEditText().getText().toString());
        instrumentation.runOnMainSync(() ->
                editNoteField.getEditText().setText("edited-note"));
        clickButton(editDialog, android.R.id.button1);
        assertTrue("Edit-row dialog dismissed on save",
                pollDialog(context.getString(R.string.sqlite_edit_row), 5_000) == null);
        clickSaveButton();
        pollDatabaseRow("linus", "edited-note", 30_000);
    }

    /**
     * Row context menu (§8.155): long-pressing a cell shows the shared-
     * construction menu with the expected item set/order; Copy JSON
     * dispatches to the clipboard and dismisses, and Edit row dispatches
     * into the migrated row form seeded from the cell row.
     */
    @Test public void rowMenuItemsCopyJsonAndEditDispatch() throws Exception {
        TextView cell = pollTextView("hello", 30_000);
        assertNotNull("Note cell rendered", cell);
        instrumentation.runOnMainSync(cell::performLongClick);
        instrumentation.waitForIdleSync();

        View menu = pollWindowContaining(
                context.getString(R.string.sqlite_edit_row), 15_000);
        assertNotNull("Row menu shown", menu);
        ListView menuList = find(menu, ListView.class);
        assertNotNull("Row menu list present", menuList);

        java.util.List<String> items = new java.util.ArrayList<>();
        AtomicReference<Integer> count = new AtomicReference<>(0);
        instrumentation.runOnMainSync(() -> {
            count.set(menuList.getAdapter().getCount());
            for (int i = 0; i < menuList.getAdapter().getCount(); i++) {
                items.add(String.valueOf(menuList.getAdapter().getItem(i)));
            }
        });
        assertEquals("Menu items for editable rowId table",
                java.util.Arrays.asList(
                        context.getString(R.string.sqlite_edit_row),
                        context.getString(R.string.sqlite_duplicate_row),
                        context.getString(R.string.sqlite_delete_row),
                        context.getString(R.string.sqlite_copy_json),
                        context.getString(R.string.sqlite_copy_insert)),
                items);

        // Cancel action keeps the shared 48dp minimum height.
        int min48 = Math.round(48 * host.getResources().getDisplayMetrics().density);
        View cancel = menu.findViewById(android.R.id.button2);
        assertNotNull("Menu Cancel button present", cancel);
        pollHeightAtLeast(cancel, min48, 10_000);

        // Copy JSON dispatch: clipboard receives the row JSON, menu dismisses.
        int copyPosition = items.indexOf(context.getString(R.string.sqlite_copy_json));
        instrumentation.runOnMainSync(() -> menuList.performItemClick(
                menuList.getAdapter().getView(copyPosition, null, menuList),
                copyPosition, menuList.getAdapter().getItemId(copyPosition)));
        instrumentation.waitForIdleSync();
        String clipped = callOffMain(() -> {
            android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) context.getSystemService(
                            Context.CLIPBOARD_SERVICE);
            android.content.ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return "";
            CharSequence text = clip.getItemAt(0).getText();
            return text == null ? "" : text.toString();
        });
        assertTrue("Clipboard holds row JSON: " + clipped,
                clipped.contains("\"hello\"") && clipped.contains("\"note\""));
        Thread.sleep(1_000);
        assertTrue("Menu dismissed after Copy JSON",
                pollWindowContaining(
                        context.getString(R.string.sqlite_copy_json), 2_000) == null
                        || !isShowing(menu));

        // Edit row dispatch reopens the migrated row form seeded from the row.
        TextView cellAgain = pollTextView("hello", 30_000);
        assertNotNull("Note cell rendered again", cellAgain);
        instrumentation.runOnMainSync(cellAgain::performLongClick);
        instrumentation.waitForIdleSync();
        View menu2 = pollWindowContaining(
                context.getString(R.string.sqlite_edit_row), 15_000);
        assertNotNull("Row menu shown again", menu2);
        ListView menuList2 = find(menu2, ListView.class);
        assertNotNull("Row menu list present again", menuList2);
        instrumentation.runOnMainSync(() -> menuList2.performItemClick(
                menuList2.getAdapter().getView(0, null, menuList2), 0,
                menuList2.getAdapter().getItemId(0)));
        instrumentation.waitForIdleSync();
        View editDialog = pollDialog(context.getString(R.string.sqlite_edit_row), 30_000);
        assertNotNull("Edit-row form opened via menu dispatch", editDialog);
        TextInputLayout noteField = fieldForColumn(editDialog, "note");
        assertNotNull("Edit note field present", noteField);
        assertEquals("Edit note seeded", "hello",
                noteField.getEditText().getText().toString());
    }

    private boolean isShowing(View dialogRoot) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root == dialogRoot) return true;
        }
        return false;
    }

    /**
     * Delete-row confirmation (§8.160): long-press menu → Delete row shows
     * the shared-construction confirmation (title/message, ≥48dp Delete
     * action); Cancel dismisses with the row intact; confirming deletes
     * and the toolbar Save write-back persists the deletion to the fixture.
     */
    @Test public void deleteRowConfirmationCancelAndConfirm() throws Exception {
        // Cancel path: row survives.
        openDeleteConfirmation();
        View confirm = pollDialog(context.getString(R.string.sqlite_delete_row), 15_000);
        assertNotNull("Delete confirmation shown", confirm);
        TextView message = confirm.findViewById(android.R.id.message);
        assertNotNull("Delete confirmation message present", message);
        assertEquals("Delete confirmation message",
                context.getString(R.string.sqlite_delete_row_confirm),
                message.getText().toString());
        int min48 = Math.round(48 * host.getResources().getDisplayMetrics().density);
        pollHeightAtLeast(confirm.findViewById(android.R.id.button1), min48, 10_000);
        clickButton(confirm, android.R.id.button2);
        assertTrue("Confirmation dismissed on Cancel",
                pollDialog(context.getString(R.string.sqlite_delete_row), 5_000) == null);
        assertNotNull("Row intact after Cancel", pollTextView("ada", 10_000));

        // Confirm path: row deleted, write-back persists it.
        openDeleteConfirmation();
        View confirm2 = pollDialog(context.getString(R.string.sqlite_delete_row), 15_000);
        assertNotNull("Delete confirmation shown again", confirm2);
        clickButton(confirm2, android.R.id.button1);
        assertTrue("Confirmation dismissed on Delete",
                pollDialog(context.getString(R.string.sqlite_delete_row), 5_000) == null);
        clickSaveButton();
        pollDatabaseRowCount(0, 30_000);
    }

    private void openDeleteConfirmation() throws Exception {
        TextView cell = pollTextView("ada", 30_000);
        assertNotNull("Ada cell rendered", cell);
        instrumentation.runOnMainSync(cell::performLongClick);
        instrumentation.waitForIdleSync();
        View menu = pollWindowContaining(
                context.getString(R.string.sqlite_edit_row), 15_000);
        assertNotNull("Row menu shown", menu);
        ListView menuList = find(menu, ListView.class);
        assertNotNull("Row menu list present", menuList);
        String deleteLabel = context.getString(R.string.sqlite_delete_row);
        AtomicReference<Integer> deletePosition = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < menuList.getAdapter().getCount(); i++) {
                if (deleteLabel.equals(String.valueOf(menuList.getAdapter().getItem(i)))) {
                    deletePosition.set(i);
                }
            }
        });
        assertTrue("Delete item position found", deletePosition.get() >= 0);
        int position = deletePosition.get();
        instrumentation.runOnMainSync(() -> menuList.performItemClick(
                menuList.getAdapter().getView(position, null, menuList), position,
                menuList.getAdapter().getItemId(position)));
        instrumentation.waitForIdleSync();
    }

    private void pollDatabaseRowCount(int expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                Integer count = callOffMain(() -> {
                    SqliteEditor editor = new SqliteEditor(fixture);
                    editor.open();
                    try {
                        SqliteEditor.TableInfo table = editor.loadTable("people");
                        return editor.loadPage(table, "", null, true, 0).totalRows;
                    } finally {
                        editor.close();
                    }
                });
                if (count != null && count == expected) return;
            } catch (Exception ignored) {
                // Write-back still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Database row count did not become " + expected);
    }

    /**
     * Save-flow dialogs (§8.161): dirty edit → toolbar Save shows the
     * non-cancelable saving dialog (collector thread polls for its text
     * during the fast save) and persists; Back with unsaved changes shows
     * the leave confirmation — Keep editing dismisses retaining dirty
     * state, Discard initiates finish.
     */
    @Test public void saveFlowProgressAndDiscardConfirmation() throws Exception {
        // Dirty the working copy via the cell editor.
        editNameCell("ada", "ada2");

        // Saving: collector watches for the saving message while saving.
        java.util.concurrent.atomic.AtomicBoolean seenSaving =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean(false);
        String savingText = context.getString(R.string.sqlite_saving);
        Thread collector = new Thread(() -> {
            while (!stop.get()) {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (findTextViewContaining(root, savingText) != null) {
                        seenSaving.set(true);
                    }
                }
                try {
                    Thread.sleep(25);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }, "sqlite-saving-collector");
        collector.start();
        try {
            clickSaveButton();
            pollDatabaseRow("ada2", "hello", 30_000);
        } finally {
            stop.set(true);
            collector.join(5_000);
        }
        assertTrue("Saving progress dialog appeared during save", seenSaving.get());
        pollTextView("Saved and verified", 15_000);

        // Dirty again, then Back → leave confirmation → Keep editing.
        // Wait for the apply to settle (save enabled = dirty && !busy) so
        // the back press is not swallowed by attemptFinish's busy guard.
        editNameCell("ada2", "ada3");
        assertTrue("Dirty and idle after second edit", pollSaveEnabled(15_000));
        clickToolbarBack();
        instrumentation.waitForIdleSync();
        View leave = pollDialog(context.getString(R.string.sqlite_leave_title), 15_000);
        assertNotNull("Leave confirmation shown", leave);
        TextView leaveMessage = leave.findViewById(android.R.id.message);
        assertNotNull("Leave message present", leaveMessage);
        assertEquals("Leave message",
                context.getString(R.string.sqlite_leave_message),
                leaveMessage.getText().toString());
        clickButton(leave, android.R.id.button3);
        assertTrue("Leave dialog dismissed on Keep editing",
                pollDialog(context.getString(R.string.sqlite_leave_title), 5_000) == null);
        assertTrue("Still dirty (save enabled) after Keep editing",
                pollSaveEnabled(10_000));

        // Back again → Discard → finish initiated.
        clickToolbarBack();
        instrumentation.waitForIdleSync();
        View leave2 = pollDialog(context.getString(R.string.sqlite_leave_title), 15_000);
        assertNotNull("Leave confirmation shown again", leave2);
        clickButton(leave2, android.R.id.button2);
        pollFinishingOrDestroyed(10_000);
    }

    private void clickToolbarBack() throws Exception {
        // Toolbar navigation affordance invokes the same attemptFinish()
        // listener as the system back callback (line ~256 in production).
        // The navigation button is the toolbar's first ImageButton child.
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                com.google.android.material.appbar.MaterialToolbar toolbar =
                        find(decor, com.google.android.material.appbar.MaterialToolbar.class);
                if (toolbar != null) {
                    found.set(find(toolbar, android.widget.ImageButton.class));
                }
            });
            if (found.get() != null) {
                instrumentation.runOnMainSync(() -> found.get().performClick());
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Toolbar back affordance not found");
    }

    private void editNameCell(String current, String replacement) throws Exception {
        TextView cell = pollTextView(current, 30_000);
        assertNotNull("Name cell rendered: " + current, cell);
        instrumentation.runOnMainSync(cell::performClick);
        instrumentation.waitForIdleSync();
        String title = context.getString(R.string.sqlite_edit_cell, "name");
        View dialog = pollDialog(title, 30_000);
        assertNotNull("Cell editor shown", dialog);
        TextInputLayout field = findLayoutByHintContaining(dialog, "name");
        assertNotNull("Name value field present", field);
        instrumentation.runOnMainSync(() -> field.getEditText().setText(replacement));
        clickButton(dialog, android.R.id.button1);
        assertTrue("Cell editor dismissed on save",
                pollDialog(title, 5_000) == null);
    }

    private boolean pollSaveEnabled(long timeoutMs) throws Exception {
        String saveLabel = context.getString(R.string.save);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                View button = findSaveButton(decor, saveLabel);
                if (button != null && button.isEnabled()) found.set(button);
            });
            if (found.get() != null) return true;
            Thread.sleep(250);
        }
        return false;
    }

    private void pollFinishingOrDestroyed(long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() ->
                    done.set(host.isFinishing() || host.isDestroyed()));
            if (Boolean.TRUE.equals(done.get())) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Activity did not begin finishing after Discard");
    }

    private static TextInputLayout findLayoutByHintContaining(View view, String needle) {
        if (view instanceof TextInputLayout layout && layout.getHint() != null
                && layout.getHint().toString().contains(needle)) {
            return layout;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextInputLayout found = findLayoutByHintContaining(group.getChildAt(i), needle);
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * Tools menu (§8.162): shared construction, exact item set/order,
     * Integrity-check dispatch lands on the migrated result dialog with
     * the healthy-fixture OK message, and Export CSV dispatch reaches the
     * delimiter picker.
     */
    @Test public void toolsMenuItemsAndIntegrityDispatch() throws Exception {
        View toolsButton = pollByContentDescription(
                context.getString(R.string.sqlite_tools), 30_000);
        assertNotNull("Tools button present", toolsButton);
        instrumentation.runOnMainSync(toolsButton::performClick);
        instrumentation.waitForIdleSync();

        View menu = pollDialog(context.getString(R.string.sqlite_tools), 30_000);
        assertNotNull("Tools menu shown", menu);
        ListView menuList = find(menu, ListView.class);
        assertNotNull("Tools list present", menuList);
        java.util.List<String> items = new java.util.ArrayList<>();
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < menuList.getAdapter().getCount(); i++) {
                items.add(String.valueOf(menuList.getAdapter().getItem(i)));
            }
        });
        assertEquals("Tools items",
                java.util.Arrays.asList(
                        context.getString(R.string.sqlite_integrity_check),
                        context.getString(R.string.sqlite_export_csv),
                        context.getString(R.string.sqlite_export_json),
                        context.getString(R.string.sqlite_export_sql),
                        context.getString(R.string.sqlite_import_csv),
                        context.getString(R.string.sqlite_restore_backup)),
                items);

        // Integrity check dispatch → result dialog (healthy fixture).
        instrumentation.runOnMainSync(() -> menuList.performItemClick(
                menuList.getAdapter().getView(0, null, menuList), 0,
                menuList.getAdapter().getItemId(0)));
        instrumentation.waitForIdleSync();
        View result = pollDialog(
                context.getString(R.string.sqlite_integrity_check), 30_000);
        assertNotNull("Integrity result dialog shown", result);
        TextView resultMessage = result.findViewById(android.R.id.message);
        assertNotNull("Integrity message present", resultMessage);
        assertEquals("Healthy fixture integrity OK",
                context.getString(R.string.sqlite_integrity_ok),
                resultMessage.getText().toString());
        clickButton(result, android.R.id.button1);
        assertTrue("Integrity dialog dismissed on OK",
                pollDialog(context.getString(R.string.sqlite_integrity_check), 5_000) == null);

        // Export CSV dispatch reaches the delimiter picker (its own
        // migration is pending; dispatch arrival is the assertion here).
        View toolsButton2 = pollByContentDescription(
                context.getString(R.string.sqlite_tools), 15_000);
        assertNotNull("Tools button present again", toolsButton2);
        instrumentation.runOnMainSync(toolsButton2::performClick);
        instrumentation.waitForIdleSync();
        View menu2 = pollDialog(context.getString(R.string.sqlite_tools), 30_000);
        assertNotNull("Tools menu shown again", menu2);
        ListView menuList2 = find(menu2, ListView.class);
        assertNotNull("Tools list present again", menuList2);
        instrumentation.runOnMainSync(() -> menuList2.performItemClick(
                menuList2.getAdapter().getView(1, null, menuList2), 1,
                menuList2.getAdapter().getItemId(1)));
        instrumentation.waitForIdleSync();
        assertNotNull("Delimiter picker reached via Export CSV",
                pollDialog(context.getString(R.string.sqlite_delimiter_title), 15_000));
    }

    private TextInputLayout fieldForColumn(View dialog, String columnNamePart) {
        TextView label = findLabel(dialog, columnNamePart);
        if (label == null || !(label.getParent() instanceof ViewGroup form)) return null;
        int labelIndex = form.indexOfChild(label);
        if (labelIndex < 0 || labelIndex + 1 >= form.getChildCount()) return null;
        return find(form.getChildAt(labelIndex + 1), TextInputLayout.class);
    }

    private MaterialCheckBox findNullBox(View dialog, String columnNamePart) {
        TextView label = findLabel(dialog, columnNamePart);
        if (label == null || !(label.getParent() instanceof ViewGroup form)) return null;
        int labelIndex = form.indexOfChild(label);
        if (labelIndex < 0 || labelIndex + 1 >= form.getChildCount()) return null;
        return find(form.getChildAt(labelIndex + 1), MaterialCheckBox.class);
    }

    private TextView findLabel(View dialog, String columnNamePart) {
        return findTextViewStartingWith(dialog, columnNamePart + " ·");
    }

    private void pollHeightAtLeast(View view, int minPx, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int seen = 0;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Integer> current = new AtomicReference<>(0);
            instrumentation.runOnMainSync(() -> current.set(view.getHeight()));
            seen = current.get();
            if (seen >= minPx) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Height " + seen + " < " + minPx);
    }

    private void pollDatabaseRow(String name, String note, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                Boolean found = callOffMain(() -> {
                    SqliteEditor editor = new SqliteEditor(fixture);
                    editor.open();
                    try {
                        SqliteEditor.TableInfo table = editor.loadTable("people");
                        SqliteEditor.Page page = editor.loadPage(table, "", null, true, 0);
                        int nameIdx = page.columnNames.indexOf("name");
                        int noteIdx = page.columnNames.indexOf("note");
                        for (SqliteEditor.Cell[] row : page.rows) {
                            if (name.equals(row[nameIdx].text)
                                    && note.equals(row[noteIdx].text)) {
                                return true;
                            }
                        }
                        return false;
                    } finally {
                        editor.close();
                    }
                });
                if (Boolean.TRUE.equals(found)) return;
            } catch (Exception ignored) {
                // Working-copy write-back still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Row not found in DB: " + name + " / " + note);
    }

    private void clickSaveButton() throws Exception {
        String saveLabel = context.getString(R.string.save);
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                View button = findSaveButton(decor, saveLabel);
                if (button != null && button.isEnabled()) found.set(button);
            });
            if (found.get() != null) {
                instrumentation.runOnMainSync(() -> found.get().performClick());
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Save button never enabled");
    }

    private static View findSaveButton(View view, String saveLabel) {
        if (view instanceof android.widget.Button
                && (saveLabel.equals(view.getContentDescription() == null
                        ? "" : view.getContentDescription().toString())
                        || (view instanceof TextView textView
                                && saveLabel.equals(textView.getText().toString())))) {
            return view;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findSaveButton(group.getChildAt(i), saveLabel);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private View pollByContentDescription(String description, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findByContentDescription(decor, description));
            });
            if (found.get() != null) return found.get();
            Thread.sleep(250);
        }
        return null;
    }

    private static View findByContentDescription(View view, String description) {
        if (description.contentEquals(
                view.getContentDescription() == null ? "" : view.getContentDescription())) {
            return view;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByContentDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private TextView pollTextView(String text, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<TextView> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                TextView candidate = findTextViewContaining(decor, text);
                if (candidate != null && candidate.isShown()) found.set(candidate);
            });
            if (found.get() != null) return found.get();
            Thread.sleep(250);
        }
        return null;
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            View found = windowContaining(title);
            if (found != null) return found;
            Thread.sleep(200);
        }
        return null;
    }

    private View pollWindowContaining(String text, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            View found = windowContaining(text);
            if (found != null) return found;
            Thread.sleep(200);
        }
        return null;
    }

    private View windowContaining(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host) continue;
            View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (titleView instanceof TextView textView
                    && text.equals(textView.getText().toString())) {
                return root;
            }
            if (findTextViewContaining(root, text) != null && root != host.getWindow().getDecorView()) {
                return root;
            }
        }
        return null;
    }

    private static TextView findTextViewStartingWith(View view, String prefix) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().toString().startsWith(prefix)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewStartingWith(group.getChildAt(i), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findTextViewContaining(View view, String needle) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().toString().contains(needle)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewContaining(group.getChildAt(i), needle);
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
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof android.app.Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof android.app.Activity activity ? activity : null;
    }

    private <T> T callOffMain(java.util.concurrent.Callable<T> task) throws Exception {
        FutureTask<T> future = new FutureTask<>(task);
        Thread thread = new Thread(future, "sqlite-row-form-io");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
    }
}
