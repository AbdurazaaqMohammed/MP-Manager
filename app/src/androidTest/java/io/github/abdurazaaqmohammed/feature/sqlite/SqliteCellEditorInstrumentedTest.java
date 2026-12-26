package io.github.abdurazaaqmohammed.feature.sqlite;

import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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
import android.widget.Spinner;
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

import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * SQLite cell editor (§8.153, #162 Spinner residue): the platform Spinner
 * mode picker is replaced by an {@code MpFields.exposedSelect} (builder
 * context, same five modes and selection semantics: 2 = integer parse with
 * keep-open error, 4 = store NULL). Drives the real viewer on a fixture
 * database: tap the {@code note} cell, assert no platform Spinner remains,
 * select Integer + invalid text (error shown, dialog stays open), then
 * select Null + Save (dialog dismisses, database cell becomes NULL).
 */
@SdkSuppress(minSdkVersion = 29)
public class SqliteCellEditorInstrumentedTest {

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
        fixtureDir = new File(context.getCacheDir(), "sqlite-cell-editor-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "people.db");
        if (fixture.exists()) fixture.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(fixture, null);
        db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT, note TEXT)");
        db.execSQL("INSERT INTO people (id, name, note) VALUES (1, 'ada', 'hello')");
        db.execSQL("INSERT INTO people (id, name, note) VALUES (2, 'grace', NULL)");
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

    @Test public void cellEditorExposedSelectValidationAndNullSave()
            throws Exception {
        // Tap the note cell ("hello") to open the cell editor.
        TextView noteCell = pollTextView("hello", host.getWindow().getDecorView(), 30_000);
        assertNotNull("Note cell rendered", noteCell);
        instrumentation.runOnMainSync(noteCell::performClick);
        instrumentation.waitForIdleSync();

        String expectedTitle = context.getString(R.string.sqlite_edit_cell, "note");
        View dialog = pollDialog(expectedTitle, 30_000);
        assertNotNull("Cell editor dialog shown", dialog);

        assertNull("No platform Spinner remains in cell editor",
                find(dialog, Spinner.class));

        TextInputLayout modeSelect = findByHint(dialog,
                context.getString(R.string.sqlite_store_as));
        assertNotNull("Exposed mode select present", modeSelect);
        assertEquals("Mode select is outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE,
                modeSelect.getBoxBackgroundMode());
        android.widget.AutoCompleteTextView modeInput =
                (android.widget.AutoCompleteTextView) modeSelect.getEditText();
        assertNotNull("Mode input present", modeInput);
        assertEquals("Mode defaults to Auto",
                context.getString(R.string.sqlite_type_auto),
                modeInput.getText().toString());

        TextInputLayout valueField = findByHintContaining(dialog, "note");
        assertNotNull("Value field present", valueField);
        assertEquals("Value field seeded with cell text", "hello",
                valueField.getEditText().getText().toString());

        // Integer mode + invalid text: keep-open error on the value field.
        selectMode(dialog, modeInput, 2);
        instrumentation.runOnMainSync(() -> valueField.getEditText().setText("abc"));
        clickButton(dialog, android.R.id.button1);
        pollError(valueField,
                context.getString(R.string.sqlite_invalid_integer), 15_000);
        Thread.sleep(1_000);
        assertNotNull("Dialog stays open on invalid integer",
                pollDialog(expectedTitle, 3_000));

        // Null mode + Save: dismisses; the edit lands in the working copy,
        // then the toolbar Save writes it back to the original file.
        selectMode(dialog, modeInput, 4);
        clickButton(dialog, android.R.id.button1);
        assertTrue("Dialog dismissed after Null save",
                pollDialog(expectedTitle, 5_000) == null);
        clickSaveButton();
        pollDatabaseNoteIsNull(30_000);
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

    private void selectMode(View dialog, android.widget.AutoCompleteTextView modeInput,
                            int position) throws Exception {
        instrumentation.runOnMainSync(modeInput::showDropDown);
        instrumentation.waitForIdleSync();
        View popup = pollDropdownPopup(dialog, 15_000);
        assertNotNull("Mode dropdown shown", popup);
        ListView list = find(popup, ListView.class);
        assertNotNull("Mode dropdown list present", list);
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(position, null, list), position,
                list.getAdapter().getItemId(position)));
        instrumentation.waitForIdleSync();
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private void pollError(TextInputLayout field, String expected, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        CharSequence seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<CharSequence> current = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> current.set(field.getError()));
            seen = current.get();
            if (expected.contentEquals(seen == null ? "" : seen)) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Field error not shown; seen: " + seen);
    }

    private void pollDatabaseNoteIsNull(long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        Boolean isNull = false;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                isNull = callOffMain(() -> {
                    SqliteEditor editor = new SqliteEditor(fixture);
                    editor.open();
                    try {
                        SqliteEditor.TableInfo table = editor.loadTable("people");
                        SqliteEditor.Page page = editor.loadPage(table, "", null, true, 0);
                        int noteIndex = page.columnNames.indexOf("note");
                        return page.rows.get(0)[noteIndex].isNull();
                    } finally {
                        editor.close();
                    }
                });
            } catch (Exception ignored) {
                isNull = false;
            }
            if (Boolean.TRUE.equals(isNull)) return;
            Thread.sleep(500);
        }
        throw new AssertionError("Database note cell did not become NULL");
    }

    private TextView pollTextView(String text, View root, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            TextView found = findTextViewContaining(root, text);
            if (found != null) return found;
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

    private static TextInputLayout findByHint(View view, String hint) {
        if (view instanceof TextInputLayout layout && layout.getHint() != null
                && hint.contentEquals(layout.getHint())) {
            return layout;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextInputLayout found = findByHint(group.getChildAt(i), hint);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextInputLayout findByHintContaining(View view, String needle) {
        if (view instanceof TextInputLayout layout && layout.getHint() != null
                && layout.getHint().toString().contains(needle)) {
            return layout;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextInputLayout found = findByHintContaining(group.getChildAt(i), needle);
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
        Thread thread = new Thread(future, "sqlite-cell-editor-io");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
    }
}
