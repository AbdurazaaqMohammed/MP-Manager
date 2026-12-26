package io.github.abdurazaaqmohammed.feature.database.realm;

import io.github.abdurazaaqmohammed.ui.database.RealmViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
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
import io.github.abdurazaaqmohammed.feature.database.DatabaseRuntimeLibs;
import io.github.abdurazaaqmohammed.feature.database.realm.RealmEditor.ClassInfo;
import io.realm.DynamicRealm;
import io.realm.RealmConfiguration;

/**
 * Realm add-class/add-field prompts (§8.174, #162 Realm surface): shared
 * BaseDialog construction with MpFields outlined fields and an exposed-
 * select type picker in builder context. Drives the real viewer on a
 * fixture Realm: schema dialog → Add class creates the class (verified
 * after write-back), then class actions → Add field creates a STRING
 * field through the exposed select (verified after write-back).
 */
@SdkSuppress(minSdkVersion = 29)
public class RealmAddPromptsInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private RealmViewerActivity host;
    private File fixture;
    private File fixtureDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        DatabaseRuntimeLibs.ensureRealmLoaded(context);
        io.realm.Realm.init(context);
        fixtureDir = new File(context.getCacheDir(), "realm-add-prompts-fixture");
        deleteTree(fixtureDir);
        assertTrue(fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "people.realm");
        RealmConfiguration config = new RealmConfiguration.Builder()
                .directory(fixtureDir)
                .name("people.realm")
                .schemaVersion(1)
                .allowWritesOnUiThread(true)
                .build();
        try (DynamicRealm realm = DynamicRealm.getInstance(config)) {
            realm.executeTransaction(r -> {
                r.getSchema().create("Person")
                        .addField("id", Long.class)
                        .addField("name", String.class)
                        .addField("score", Double.class)
                        .addPrimaryKey("id");
                r.createObject("Person", 1L).set("name", "ada");
            });
        }
        assertTrue("Realm fixture created", fixture.isFile());

        Intent intent = new Intent(context, RealmViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(RealmViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(RealmViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath());
        host = (RealmViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        deleteTree(fixtureDir);
    }

    @Test public void addClassAndAddFieldPromptsCreateSchemaObjects()
            throws Exception {
        pollTextInDecor("ada", 30_000);

        // --- Add class via schema dialog ---
        View schemaButton = pollByContentDescription(
                context.getString(R.string.database_schema_action), 30_000);
        assertNotNull("Schema button present", schemaButton);
        instrumentation.runOnMainSync(schemaButton::performClick);
        instrumentation.waitForIdleSync();
        View schemaDialog = pollDialog(
                context.getString(R.string.database_schema_action), 30_000);
        assertNotNull("Schema dialog shown", schemaDialog);

        View addClassButton = findButtonByText(schemaDialog,
                context.getString(R.string.database_add_class));
        assertNotNull("Add-class button present", addClassButton);
        instrumentation.runOnMainSync(addClassButton::performClick);
        instrumentation.waitForIdleSync();

        View addClassDialog = pollDialog(
                context.getString(R.string.database_add_class), 30_000);
        assertNotNull("Add-class prompt shown", addClassDialog);
        TextInputLayout nameLayout = findLayoutByHint(addClassDialog,
                context.getString(R.string.database_class_name));
        assertNotNull("Class-name outlined field present", nameLayout);
        assertEquals("Class-name field outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE,
                nameLayout.getBoxBackgroundMode());
        instrumentation.runOnMainSync(() ->
                nameLayout.getEditText().setText("Pet"));
        clickButton(addClassDialog, android.R.id.button1);
        assertTrue("Add-class prompt dismissed on save",
                pollDialog(context.getString(R.string.database_add_class), 5_000) == null);
        clickSaveButton();
        dismissSavedDialogIfPresent();
        // NOTE: do not open the fixture here — a read-write open between
        // saves mutates its bytes and trips the next save's fingerprint
        // check (cf. §8.168). The created class is verified from the
        // reopened schema dialog below instead.

        // --- Add field via class actions ---
        // Schema dialog is still showing its stale snapshot; dismiss it and
        // reopen so the class cards reflect current schema.
        dismissDialog(schemaDialog);
        assertTrue("Schema dialog dismissed before reopen",
                pollDialog(context.getString(R.string.database_schema_action), 5_000) == null);
        View schemaButton2 = pollByContentDescription(
                context.getString(R.string.database_schema_action), 30_000);
        assertNotNull("Schema button present again", schemaButton2);
        instrumentation.runOnMainSync(schemaButton2::performClick);
        instrumentation.waitForIdleSync();
        View schemaDialog2 = pollDialog(
                context.getString(R.string.database_schema_action), 30_000);
        assertNotNull("Schema dialog shown again", schemaDialog2);
        assertNotNull("Created Pet class card listed",
                pollTextViewInWindow(schemaDialog2, "Pet", 15_000));

        TextView personCardTitle = pollTextViewInWindow(schemaDialog2, "Person · PK", 15_000);
        assertNotNull("Person card present", personCardTitle);
        instrumentation.runOnMainSync(() -> {
            View current = personCardTitle;
            while (current != null && !(current instanceof com.google.android.material.card.MaterialCardView)) {
                current = current.getParent() instanceof View parent ? parent : null;
            }
            assertNotNull("Person card ancestor", current);
            current.performClick();
        });
        instrumentation.waitForIdleSync();
        View actions = pollDialog("Person", 30_000);
        assertNotNull("Class actions dialog shown", actions);
        ListView actionsList = find(actions, ListView.class);
        assertNotNull("Class actions list present", actionsList);
        instrumentation.runOnMainSync(() -> actionsList.performItemClick(
                actionsList.getAdapter().getView(0, null, actionsList), 0,
                actionsList.getAdapter().getItemId(0)));
        instrumentation.waitForIdleSync();

        View addFieldDialog = pollDialog(
                context.getString(R.string.database_add_field), 30_000);
        assertNotNull("Add-field prompt shown", addFieldDialog);
        TextInputLayout fieldNameLayout = findLayoutByHint(addFieldDialog,
                context.getString(R.string.database_field_name));
        assertNotNull("Field-name outlined field present", fieldNameLayout);
        TextInputLayout typeLayout = findLayoutByHint(addFieldDialog,
                context.getString(R.string.database_field_type));
        assertNotNull("Field-type exposed select present", typeLayout);
        android.widget.AutoCompleteTextView typeInput =
                (android.widget.AutoCompleteTextView) typeLayout.getEditText();
        assertEquals("Type defaults to first addable (INTEGER)", "INTEGER",
                typeInput.getText().toString());

        instrumentation.runOnMainSync(() -> {
            fieldNameLayout.getEditText().setText("nickname");
            typeInput.showDropDown();
        });
        instrumentation.waitForIdleSync();
        View typePopup = pollDropdownPopup(addFieldDialog, 15_000);
        assertNotNull("Type dropdown shown", typePopup);
        ListView typeList = find(typePopup, ListView.class);
        assertNotNull("Type dropdown list present", typeList);
        AtomicReference<Integer> stringIndex = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < typeList.getAdapter().getCount(); i++) {
                if ("STRING".equals(String.valueOf(typeList.getAdapter().getItem(i)))) {
                    stringIndex.set(i);
                }
            }
        });
        assertTrue("STRING type offered", stringIndex.get() >= 0);
        int stringPos = stringIndex.get();
        instrumentation.runOnMainSync(() -> typeList.performItemClick(
                typeList.getAdapter().getView(stringPos, null, typeList), stringPos,
                typeList.getAdapter().getItemId(stringPos)));
        instrumentation.waitForIdleSync();
        assertEquals("Type selection applied", "STRING", typeInput.getText().toString());

        MaterialCheckBox primaryBox = findCheckBoxByText(addFieldDialog,
                context.getString(R.string.database_field_primary));
        assertNotNull("Primary checkbox present", primaryBox);
        assertTrue("Primary checkbox unchecked by default", !primaryBox.isChecked());

        clickButton(addFieldDialog, android.R.id.button1);
        assertTrue("Add-field prompt dismissed on save",
                pollDialog(context.getString(R.string.database_add_field), 5_000) == null);
        clickSaveButton();
        dismissSavedDialogIfPresent();
        pollDatabaseHasField("Person", "nickname", 30_000);
    }


    /**
     * Schema sheet + class actions (§8.175): migrated shared construction —
     * sheet shows version header + class cards, card opens actions with the
     * exact item set, Add field dispatches into the §8.174 prompt (Cancel
     * returns to the sheet), Delete class dispatches into its confirmation
     * (Cancel leaves the class intact).
     */
    @Test public void schemaSheetAndClassActionsDispatch() throws Exception {
        View schemaButton = pollByContentDescription(
                context.getString(R.string.database_schema_action), 30_000);
        assertNotNull("Schema button present", schemaButton);
        instrumentation.runOnMainSync(schemaButton::performClick);
        instrumentation.waitForIdleSync();

        View sheet = pollDialog(
                context.getString(R.string.database_schema_action), 30_000);
        assertNotNull("Schema sheet shown", sheet);
        assertNotNull("Schema version header shown",
                pollTextViewInWindow(sheet, "Schema version", 15_000));
        TextView personTitle = pollTextViewInWindow(sheet, "Person · PK", 15_000);
        assertNotNull("Person card present", personTitle);
        assertNotNull("Person fields listed",
                pollTextViewInWindow(sheet, "name", 15_000));

        // Card → class actions (exact items) → Add field → prompt → Cancel.
        clickCardAncestor(personTitle);
        View actions = pollDialog("Person", 30_000);
        assertNotNull("Class actions dialog shown", actions);
        ListView actionsList = find(actions, ListView.class);
        assertNotNull("Class actions list present", actionsList);
        java.util.List<String> items = new java.util.ArrayList<>();
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < actionsList.getAdapter().getCount(); i++) {
                items.add(String.valueOf(actionsList.getAdapter().getItem(i)));
            }
        });
        assertEquals("Class action items",
                java.util.Arrays.asList(
                        context.getString(R.string.database_add_field),
                        context.getString(R.string.database_clear_class),
                        context.getString(R.string.database_delete_class)),
                items);
        instrumentation.runOnMainSync(() -> actionsList.performItemClick(
                actionsList.getAdapter().getView(0, null, actionsList), 0,
                actionsList.getAdapter().getItemId(0)));
        instrumentation.waitForIdleSync();
        View addField = pollDialog(context.getString(R.string.database_add_field), 30_000);
        assertNotNull("Add-field prompt opened via actions dispatch", addField);
        clickButton(addField, android.R.id.button2);
        assertTrue("Add-field prompt dismissed on Cancel",
                pollDialog(context.getString(R.string.database_add_field), 5_000) == null);
        assertNotNull("Schema sheet still showing underneath",
                pollDialog(context.getString(R.string.database_schema_action), 10_000));

        // Card → actions → Delete class → confirmation → Cancel.
        TextView personTitle2 = pollTextViewInWindow(sheet, "Person · PK", 15_000);
        assertNotNull("Person card present again", personTitle2);
        clickCardAncestor(personTitle2);
        View actions2 = pollDialog("Person", 30_000);
        assertNotNull("Class actions dialog shown again", actions2);
        ListView actionsList2 = find(actions2, ListView.class);
        assertNotNull("Class actions list present again", actionsList2);
        instrumentation.runOnMainSync(() -> actionsList2.performItemClick(
                actionsList2.getAdapter().getView(2, null, actionsList2), 2,
                actionsList2.getAdapter().getItemId(2)));
        instrumentation.waitForIdleSync();
        String deleteTitle = context.getString(R.string.database_delete_class_title, "Person");
        View confirm = pollDialog(deleteTitle, 30_000);
        assertNotNull("Delete-class confirmation shown", confirm);
        clickButton(confirm, android.R.id.button2);
        assertTrue("Delete confirmation dismissed on Cancel",
                pollDialog(deleteTitle, 5_000) == null);
        clickButton(sheet, android.R.id.button1);
        assertTrue("Schema sheet dismissed on OK",
                pollDialog(context.getString(R.string.database_schema_action), 5_000) == null);
    }

    private void clickCardAncestor(TextView title) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View current = title;
            while (current != null
                    && !(current instanceof com.google.android.material.card.MaterialCardView)) {
                current = current.getParent() instanceof View parent ? parent : null;
            }
            assertNotNull("Card ancestor found", current);
            current.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    /**
     * Row-form editor (§8.176): builder-context MpFields outlined fields +
     * Material null checkboxes. Add-row inserts through the migrated form
     * (verified via grid after write-back — engine reads of the fixture
     * between saves would trip the fingerprint check), then cell-click
     * edit updates the score (verified in DB after final write-back).
     */
    @Test public void rowFormInsertAndEditThroughMigratedFields() throws Exception {
        pollTextInDecor("ada", 30_000);

        View addButton = pollByContentDescription(
                context.getString(R.string.sqlite_add_row), 30_000);
        assertNotNull("Add-row button present", addButton);
        instrumentation.runOnMainSync(addButton::performClick);
        instrumentation.waitForIdleSync();

        View dialog = pollDialog(context.getString(R.string.sqlite_add_row), 30_000);
        assertNotNull("Add-row dialog shown", dialog);

        TextInputLayout idField = findLayoutByHintContaining(dialog, "id ·");
        TextInputLayout nameField = findLayoutByHintContaining(dialog, "name ·");
        TextInputLayout scoreField = findLayoutByHintContaining(dialog, "score ·");
        assertNotNull("ID field present", idField);
        assertNotNull("Name field present", nameField);
        assertNotNull("Score field present; hints=" + collectHints(dialog), scoreField);
        assertEquals("ID field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                idField.getBoxBackgroundMode());
        assertEquals("ID helper is primary-key note",
                context.getString(R.string.database_primary_key),
                idField.getHelperText() == null ? null : idField.getHelperText().toString());

        MaterialCheckBox scoreNullBox = findNullBoxAfter(dialog, scoreField);
        assertNotNull("Score null checkbox present", scoreNullBox);
        int min48 = Math.round(48 * host.getResources().getDisplayMetrics().density);
        pollHeightAtLeast(scoreNullBox, min48, 10_000);

        instrumentation.runOnMainSync(() -> {
            idField.getEditText().setText("2");
            nameField.getEditText().setText("linus");
            scoreField.getEditText().setText("33.5");
        });
        clickButton(dialog, android.R.id.button1);
        assertTrue("Add-row dialog dismissed on save",
                pollDialog(context.getString(R.string.sqlite_add_row), 5_000) == null);
        clickSaveButton();
        dismissSavedDialogIfPresent();
        pollTextInDecor("linus", 30_000);
        pollTextInDecor("33.5", 15_000);

        // Edit via cell click: score reseeded, PK disabled, update persists.
        TextView linusCell = pollTextViewInDecor("linus", 15_000);
        assertNotNull("Inserted cell rendered", linusCell);
        instrumentation.runOnMainSync(linusCell::performClick);
        instrumentation.waitForIdleSync();
        View editDialog = pollDialog(context.getString(R.string.database_edit_row), 30_000);
        assertNotNull("Edit-row dialog shown", editDialog);
        TextInputLayout editScore = findLayoutByHintContaining(editDialog, "score ·");
        TextInputLayout editId = findLayoutByHintContaining(editDialog, "id ·");
        assertNotNull("Edit score field present", editScore);
        assertNotNull("Edit ID field present", editId);
        assertEquals("Score seeded from cell", "33.5",
                editScore.getEditText().getText().toString());
        assertTrue("PK field disabled in edit mode",
                !editId.getEditText().isEnabled());
        instrumentation.runOnMainSync(() -> editScore.getEditText().setText("44.5"));
        clickButton(editDialog, android.R.id.button1);
        assertTrue("Edit dialog dismissed on save",
                pollDialog(context.getString(R.string.database_edit_row), 5_000) == null);
        clickSaveButton();
        dismissSavedDialogIfPresent();
        pollDatabaseRow("linus", "44.5", 30_000);
    }

    private void pollDatabaseRow(String name, String score, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                Boolean found = callOffMain(() -> {
                    RealmEditor editor = new RealmEditor(fixture);
                    editor.open();
                    try {
                        RealmEditor.Page page = editor.loadPage("Person", 0);
                        int nameIdx = page.fieldNames.indexOf("name");
                        int scoreIdx = page.fieldNames.indexOf("score");
                        for (String[] row : page.rows) {
                            if (name.equals(row[nameIdx])
                                    && score.equals(row[scoreIdx])) {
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
                // Write-back still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Row not found in DB: " + name + " / " + score);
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

    private static String collectHints(View view) {
        java.util.List<String> hints = new java.util.ArrayList<>();
        collectHints(view, hints);
        return hints.toString();
    }

    private static void collectHints(View view, java.util.List<String> out) {
        if (view instanceof TextInputLayout layout && layout.getHint() != null) {
            out.add(layout.getHint().toString());
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collectHints(group.getChildAt(i), out);
            }
        }
    }

    private MaterialCheckBox findNullBoxAfter(View dialog, TextInputLayout field) {
        // Null checkbox is the next sibling after the field's layout in the form body.
        if (!(field.getParent() instanceof ViewGroup body)) return null;
        int index = body.indexOfChild(field);
        if (index < 0 || index + 1 >= body.getChildCount()) return null;
        View next = body.getChildAt(index + 1);
        return next instanceof MaterialCheckBox box ? box : null;
    }

    private TextView pollTextViewInDecor(String text, long timeoutMs) throws Exception {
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
     * Row context menu (§8.177): shared construction, exact item set/order,
     * Edit dispatch into the §8.176 row form, Delete dispatch into the
     * migrated confirmation — Cancel keeps the row, confirming deletes it
     * and the toolbar Save write-back persists the deletion.
     */
    @Test public void rowMenuEditAndDeleteDispatch() throws Exception {
        // Edit dispatch: menu → Edit row → migrated form → Cancel.
        View menu = openRowMenu("ada");
        ListView menuList = find(menu, ListView.class);
        assertNotNull("Row menu list present", menuList);
        java.util.List<String> items = new java.util.ArrayList<>();
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < menuList.getAdapter().getCount(); i++) {
                items.add(String.valueOf(menuList.getAdapter().getItem(i)));
            }
        });
        assertEquals("Row menu items",
                java.util.Arrays.asList(
                        context.getString(R.string.database_edit_row),
                        context.getString(R.string.database_delete_row)),
                items);
        clickListItem(menuList, 0);
        View editDialog = pollDialog(context.getString(R.string.database_edit_row), 30_000);
        assertNotNull("Edit-row form opened via menu dispatch", editDialog);
        clickButton(editDialog, android.R.id.button2);
        assertTrue("Edit form dismissed on Cancel",
                pollDialog(context.getString(R.string.database_edit_row), 5_000) == null);

        // Delete dispatch → confirmation → Cancel keeps the row.
        View confirm = openDeleteConfirmation();
        TextView message = confirm.findViewById(android.R.id.message);
        assertNotNull("Delete confirmation message present", message);
        assertEquals("Delete confirmation message",
                context.getString(R.string.database_delete_row_message),
                message.getText().toString());
        clickButton(confirm, android.R.id.button2);
        assertTrue("Confirmation dismissed on Cancel",
                pollDialog(context.getString(R.string.database_delete_row_title), 5_000) == null);
        pollTextInDecor("ada", 10_000);

        // Delete dispatch → confirm → row gone, write-back persists.
        View confirm2 = openDeleteConfirmation();
        View deleteButton = confirm2.findViewById(android.R.id.button1);
        assertNotNull("Delete button present", deleteButton);
        assertEquals("Delete button label",
                context.getString(R.string.database_delete_row),
                ((TextView) deleteButton).getText().toString());
        clickButton(confirm2, android.R.id.button1);
        assertTrue("Confirmation dismissed on Delete",
                pollDialog(context.getString(R.string.database_delete_row_title), 5_000) == null);
        pollTextAbsentInDecor("ada", 15_000);
        clickSaveButton();
        pollDatabaseNameAbsent("ada", 30_000);
    }

    private View openDeleteConfirmation() throws Exception {
        View menu = openRowMenu("ada");
        ListView list = find(menu, ListView.class);
        assertNotNull("Row menu list present", list);
        clickListItem(list, 1);
        View confirm = pollDialog(
                context.getString(R.string.database_delete_row_title), 30_000);
        assertNotNull("Delete confirmation shown", confirm);
        return confirm;
    }

    private View openRowMenu(String cellText) throws Exception {
        TextView cell = pollTextViewInDecor(cellText, 30_000);
        assertNotNull("Cell rendered: " + cellText, cell);
        AtomicReference<Boolean> longClicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            View current = cell;
            while (current != null && !longClicked.get()) {
                if (current instanceof android.widget.TableRow) {
                    longClicked.set(current.performLongClick());
                }
                current = current.getParent() instanceof View parent ? parent : null;
            }
        });
        assertTrue("Row long-click dispatched", Boolean.TRUE.equals(longClicked.get()));
        instrumentation.waitForIdleSync();
        View menu = pollDialog(context.getString(R.string.database_row_actions), 30_000);
        assertNotNull("Row menu shown", menu);
        return menu;
    }

    private void clickListItem(ListView list, int position) throws Exception {
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(position, null, list), position,
                list.getAdapter().getItemId(position)));
        instrumentation.waitForIdleSync();
    }


    private void pollTextAbsentInDecor(String text, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> present = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                TextView candidate = findTextViewContaining(decor, text);
                present.set(candidate != null && candidate.isShown());
            });
            if (Boolean.FALSE.equals(present.get())) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Text still rendered: " + text);
    }

    private void pollDatabaseNameAbsent(String expected, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                Boolean found = callOffMain(() -> {
                    RealmEditor editor = new RealmEditor(fixture);
                    editor.open();
                    try {
                        RealmEditor.Page page = editor.loadPage("Person", 0);
                        int nameIdx = page.fieldNames.indexOf("name");
                        for (String[] row : page.rows) {
                            if (expected.equals(row[nameIdx])) return true;
                        }
                        return false;
                    } finally {
                        editor.close();
                    }
                });
                if (Boolean.FALSE.equals(found)) return;
            } catch (Exception ignored) {
                // Write-back still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Database name still present: " + expected);
    }

    /**
     * Save-flow dialogs (§8.178): dirty via row-form edit, toolbar Save shows
     * the non-cancelable saving dialog (collector thread polls for its title
     * during the fast save) then the migrated Saved dialog; write-back
     * verified in DB. A second dirty edit + toolbar back shows the leave
     * confirmation — Keep editing retains dirty state, Discard initiates
     * finish.
     */
    @Test public void saveFlowProgressSavedAndDiscardConfirmation() throws Exception {
        editNameCell("ada", "ada2");
        assertTrue("Dirty save enabled after edit", pollSaveEnabled(15_000));

        java.util.concurrent.atomic.AtomicBoolean seenSaving =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean stop =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        String savingTitle = context.getString(R.string.database_saving);
        Thread collector = new Thread(() -> {
            while (!stop.get()) {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (ownerActivity(root) != host) continue;
                    View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                    if (titleView instanceof TextView textView
                            && savingTitle.equals(textView.getText().toString())) {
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
        }, "realm-saving-collector");
        collector.start();
        try {
            clickSaveButton();
            View saved = pollDialog(context.getString(R.string.database_saved), 30_000);
            assertNotNull("Saved dialog shown", saved);
            TextView savedMessage = saved.findViewById(android.R.id.message);
            assertNotNull("Saved message present", savedMessage);
            assertTrue("Saved message non-empty", savedMessage.getText().length() > 0);
            clickButton(saved, android.R.id.button1);
            assertTrue("Saved dialog dismissed on OK",
                    pollDialog(context.getString(R.string.database_saved), 5_000) == null);
        } finally {
            stop.set(true);
            collector.join(5_000);
        }
        assertTrue("Saving progress dialog appeared during save", seenSaving.get());
        pollDatabaseName("ada2", 30_000);

        // Dirty again → leave confirmation → Keep editing retains dirty.
        editNameCell("ada2", "ada3");
        assertTrue("Dirty save enabled after second edit", pollSaveEnabled(15_000));
        clickToolbarBack();
        View leave = pollDialog(context.getString(R.string.sqlite_leave_title), 30_000);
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
        View leave2 = pollDialog(context.getString(R.string.sqlite_leave_title), 30_000);
        assertNotNull("Leave confirmation shown again", leave2);
        clickButton(leave2, android.R.id.button2);
        pollFinishingOrDestroyed(15_000);
    }

    private void editNameCell(String current, String replacement) throws Exception {
        TextView cell = pollTextViewInDecor(current, 30_000);
        assertNotNull("Name cell rendered: " + current, cell);
        instrumentation.runOnMainSync(cell::performClick);
        instrumentation.waitForIdleSync();
        View dialog = pollDialog(context.getString(R.string.database_edit_row), 30_000);
        assertNotNull("Edit-row dialog shown", dialog);
        TextInputLayout nameField = findLayoutByHintContaining(dialog, "name ·");
        assertNotNull("Name field present", nameField);
        instrumentation.runOnMainSync(() -> nameField.getEditText().setText(replacement));
        clickButton(dialog, android.R.id.button1);
        assertTrue("Edit dialog dismissed on save",
                pollDialog(context.getString(R.string.database_edit_row), 5_000) == null);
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

    private void clickToolbarBack() throws Exception {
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

    private void pollDatabaseName(String expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                Boolean found = callOffMain(() -> {
                    RealmEditor editor = new RealmEditor(fixture);
                    editor.open();
                    try {
                        RealmEditor.Page page = editor.loadPage("Person", 0);
                        int nameIdx = page.fieldNames.indexOf("name");
                        for (String[] row : page.rows) {
                            if (expected.equals(row[nameIdx])) return true;
                        }
                        return false;
                    } finally {
                        editor.close();
                    }
                });
                if (Boolean.TRUE.equals(found)) return;
            } catch (Exception ignored) {
                // Write-back still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Database name not found: " + expected);
    }

    /**
     * Programmatic chrome text (§8.179): Realm has no search field (unlike
     * the SQLite/H2 viewers) — its info/empty status views are the bounded
     * programmatic-text surface. With no custom app font they keep the
     * system default; with one selected they take it via AppFont.applyTo.
     */
    @Test public void programmaticChromeTextUsesAppFont() throws Exception {
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .edit().remove(io.github.abdurazaaqmohammed.ui.common.util.AppFont.PREF_KEY)
                .commit();
        finishHost();
        launch(fixture);
        pollTextInDecor("ada", 30_000);
        assertSame("Info view default typeface without custom font",
                Typeface.DEFAULT, textViewField("infoView").getTypeface());
        assertSame("Empty view default typeface without custom font",
                Typeface.DEFAULT, textViewField("emptyView").getTypeface());

        File fontFile = new File(fixtureDir, "chrome-font.ttf");
        try (java.io.InputStream in = context.getAssets().open("fonts/mono.ttf");
             java.io.OutputStream out = java.nio.file.Files.newOutputStream(fontFile.toPath())) {
            in.transferTo(out);
        }
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .edit().putString(
                        io.github.abdurazaaqmohammed.ui.common.util.AppFont.PREF_KEY,
                        fontFile.getAbsolutePath())
                .commit();
        try {
            finishHost();
            launch(fixture);
            pollTextInDecor("ada", 30_000);
            Typeface infoTypeface = textViewField("infoView").getTypeface();
            Typeface emptyTypeface = textViewField("emptyView").getTypeface();
            assertNotNull("Info view custom typeface", infoTypeface);
            assertNotNull("Empty view custom typeface", emptyTypeface);
            assertTrue("Info view uses custom app font",
                    infoTypeface != Typeface.DEFAULT);
            assertTrue("Empty view uses custom app font",
                    emptyTypeface != Typeface.DEFAULT);
        } finally {
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                    .edit().remove(
                            io.github.abdurazaaqmohammed.ui.common.util.AppFont.PREF_KEY)
                    .commit();
            fontFile.delete();
        }
    }

    private void finishHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void launch(File dbFile) throws Exception {
        Intent intent = new Intent(context, RealmViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(RealmViewerActivity.EXTRA_DB_PATH, dbFile.getAbsolutePath())
                .putExtra(RealmViewerActivity.EXTRA_ORIGINAL_PATH, dbFile.getAbsolutePath());
        host = (RealmViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    private TextView textViewField(String name) throws Exception {
        AtomicReference<TextView> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                java.lang.reflect.Field field =
                        RealmViewerActivity.class.getDeclaredField(name);
                field.setAccessible(true);
                value.set((TextView) field.get(host));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    private void pollDatabaseHasField(String className, String fieldName, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                Boolean found = callOffMain(() -> {
                    RealmEditor editor = new RealmEditor(fixture);
                    editor.open();
                    try {
                        for (ClassInfo info : editor.loadClasses()) {
                            if (!className.equals(info.name)) continue;
                            for (RealmEditor.Field field : info.fields) {
                                if (fieldName.equals(field.name)) return true;
                            }
                        }
                        return false;
                    } finally {
                        editor.close();
                    }
                });
                if (Boolean.TRUE.equals(found)) return;
            } catch (Exception ignored) {
                // Write-back still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Field not found in DB: " + className + "." + fieldName);
    }

    private void dismissSavedDialogIfPresent() throws Exception {
        View saved = pollDialog(context.getString(R.string.database_saved), 3_000);
        if (saved != null) {
            clickButton(saved, android.R.id.button1);
        }
    }

    private void dismissDialog(View dialog) throws Exception {
        instrumentation.runOnMainSync(() -> {
            long now = SystemClock.uptimeMillis();
            dialog.dispatchKeyEvent(new android.view.KeyEvent(
                    now, now, android.view.KeyEvent.ACTION_DOWN,
                    android.view.KeyEvent.KEYCODE_BACK, 0));
            dialog.dispatchKeyEvent(new android.view.KeyEvent(
                    now, now + 50, android.view.KeyEvent.ACTION_UP,
                    android.view.KeyEvent.KEYCODE_BACK, 0));
        });
        instrumentation.waitForIdleSync();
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

    private View findButtonByText(View root, String text) {
        if (root instanceof android.widget.Button button
                && button.getText() != null
                && text.contentEquals(button.getText())) {
            return button;
        }
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findButtonByText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private MaterialCheckBox findCheckBoxByText(View root, String text) {
        if (root instanceof MaterialCheckBox box && box.getText() != null
                && text.contentEquals(box.getText())) {
            return box;
        }
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                MaterialCheckBox found = findCheckBoxByText(group.getChildAt(i), text);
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
            throws Exception {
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

    private void pollTextInDecor(String text, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> found = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                TextView candidate = findTextViewContaining(decor, text);
                found.set(candidate != null && candidate.isShown());
            });
            if (Boolean.TRUE.equals(found.get())) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Text not rendered: " + text);
    }

    private TextView pollTextViewInWindow(View root, String text, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<TextView> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() ->
                    found.set(findTextViewContaining(root, text)));
            if (found.get() != null) return found.get();
            Thread.sleep(250);
        }
        return null;
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View pollDropdownPopup(View dialogRoot, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == dialogRoot || ownerActivity(root) != host) continue;
                if (find(root, ListView.class) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private static TextInputLayout findLayoutByHint(View view, String hint) {
        if (view instanceof TextInputLayout layout && layout.getHint() != null
                && hint.contentEquals(layout.getHint())) {
            return layout;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextInputLayout found = findLayoutByHint(group.getChildAt(i), hint);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findTextViewExact(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewExact(group.getChildAt(i), text);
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
        Thread thread = new Thread(future, "realm-add-prompts-io");
        thread.start();
        return future.get(60, TimeUnit.SECONDS);
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
