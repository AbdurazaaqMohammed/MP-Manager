package io.github.abdurazaaqmohammed.feature.database.h2;

import io.github.abdurazaaqmohammed.ui.database.H2ViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.database.DatabaseRuntimeLibs;

/**
 * H2 row-form + open-failure dialogs (§8.168, #162 H2 surface): shared
 * BaseDialog construction with MpFields outlined per-column fields in
 * builder context. Drives the real viewer on a JDBC-created fixture:
 * add-row insert (PK helper, typed values) and edit-row update verified
 * in the database, plus the migrated open-failure dialog on a garbage
 * fixture.
 */
@SdkSuppress(minSdkVersion = 29)
public class H2RowFormInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private H2ViewerActivity host;
    private File fixture;
    private File garbage;
    private File fixtureDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixtureDir = new File(context.getCacheDir(), "h2-row-form-fixture");
        deleteTree(fixtureDir);
        assertTrue(fixtureDir.mkdirs());
        DatabaseRuntimeLibs.ensureH2Driver(context);
        File base = new File(fixtureDir, "people");
        try (Connection c = DriverManager.getConnection(
                "jdbc:h2:file:" + base.getAbsolutePath(), "sa", "");
             Statement s = c.createStatement()) {
            s.execute("CREATE TABLE people(id INT PRIMARY KEY, name VARCHAR(64), score INT)");
            s.execute("INSERT INTO people VALUES(1, 'ada', 10)");
        }
        fixture = new File(fixtureDir, "people.mv.db");
        assertTrue("H2 fixture created", fixture.isFile());
        garbage = new File(fixtureDir, "garbage.mv.db");
        Files.write(garbage.toPath(),
                "not an h2 database at all, just bytes".getBytes(StandardCharsets.UTF_8));
    }

    @After public void tearDown() {
        finishHost();
        deleteTree(fixtureDir);
    }

    @Test public void h2RowFormInsertEditAndOpenFailure() throws Exception {
        launch(fixture);
        pollTextInDecor("ada", 30_000);

        // --- Add row via the migrated outlined fields ---
        View addButton = pollByContentDescription(
                context.getString(R.string.sqlite_add_row), 30_000);
        assertNotNull("Add-row button present", addButton);
        instrumentation.runOnMainSync(addButton::performClick);
        instrumentation.waitForIdleSync();

        View dialog = pollDialog(context.getString(R.string.sqlite_add_row), 30_000);
        assertNotNull("Add-row dialog shown", dialog);

        TextInputLayout idField = findLayoutByHintContaining(dialog, "ID");
        assertNotNull("ID field present", idField);
        assertEquals("ID field outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE, idField.getBoxBackgroundMode());
        assertEquals("ID helper is primary-key note",
                context.getString(R.string.database_primary_key),
                idField.getHelperText() == null ? null : idField.getHelperText().toString());
        assertTrue("ID edit is TextInputEditText",
                idField.getEditText() instanceof TextInputEditText);

        TextInputLayout nameField = findLayoutByHintContaining(dialog, "NAME");
        TextInputLayout scoreField = findLayoutByHintContaining(dialog, "SCORE");
        assertNotNull("Name field present", nameField);
        assertNotNull("Score field present", scoreField);

        instrumentation.runOnMainSync(() -> {
            idField.getEditText().setText("2");
            nameField.getEditText().setText("linus");
            scoreField.getEditText().setText("33");
        });
        clickButton(dialog, android.R.id.button1);
        assertTrue("Add-row dialog dismissed on save",
                pollDialog(context.getString(R.string.sqlite_add_row), 5_000) == null);
        clickSaveButton();
        // Verify via the grid (working copy), not the original file: opening
        // the fixture read-write here would mutate its bytes and trip the
        // second save's fingerprint check.
        pollTextView("linus", 30_000);
        pollTextView("33", 15_000);
        dismissSavedDialogIfPresent();

        // --- Edit row via cell click ---
        TextView linusCell = pollTextView("linus", 15_000);
        assertNotNull("Inserted cell rendered", linusCell);
        instrumentation.runOnMainSync(linusCell::performClick);
        instrumentation.waitForIdleSync();

        View editDialog = pollDialog(context.getString(R.string.database_edit_row), 30_000);
        assertNotNull("Edit-row dialog shown", editDialog);
        TextInputLayout editScore = findLayoutByHintContaining(editDialog, "SCORE");
        assertNotNull("Edit score field present", editScore);
        assertEquals("Score seeded from cell", "33",
                editScore.getEditText().getText().toString());
        TextInputLayout editId = findLayoutByHintContaining(editDialog, "ID");
        assertNotNull("Edit ID field present", editId);
        assertFalse("PK field disabled in edit mode",
                editId.getEditText().isEnabled());
        instrumentation.runOnMainSync(() -> editScore.getEditText().setText("44"));
        clickButton(editDialog, android.R.id.button1);
        assertTrue("Edit dialog dismissed on save",
                pollDialog(context.getString(R.string.database_edit_row), 5_000) == null);
        pollTextInDecor("44", 15_000);
        clickSaveButton();
        pollDatabaseRow("linus", "44", 30_000);

        // --- Open failure on garbage fixture ---
        finishHost();
        launch(garbage);
        View failure = pollDialog(context.getString(R.string.database_h2_title), 30_000);
        assertNotNull("Open-failure dialog shown", failure);
        clickButton(failure, android.R.id.button1);
        pollFinishingOrDestroyed(15_000);
    }

    private void launch(File dbFile) throws Exception {
        Intent intent = new Intent(context, H2ViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(H2ViewerActivity.EXTRA_DB_PATH, dbFile.getAbsolutePath())
                .putExtra(H2ViewerActivity.EXTRA_ORIGINAL_PATH, dbFile.getAbsolutePath());
        host = (H2ViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    private void finishHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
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

    private void dismissSavedDialogIfPresent() throws Exception {
        View saved = pollDialog(context.getString(R.string.database_saved), 3_000);
        if (saved != null) {
            clickButton(saved, android.R.id.button1);
            assertTrue("Saved dialog dismissed on OK",
                    pollDialog(context.getString(R.string.database_saved), 5_000) == null);
        }
    }

    private void pollDatabaseRow(String name, String score, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                Boolean found = callOffMain(() -> {
                    H2Editor editor = new H2Editor(context, fixture);
                    editor.open();
                    try {
                        H2Editor.Table table = editor.loadTable("PUBLIC", "people");
                        H2Editor.Page page = editor.loadPage(table, "", null, true, 0);
                        int nameIdx = page.columnNames.indexOf("NAME");
                        int scoreIdx = page.columnNames.indexOf("SCORE");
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
                // Insert/update still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        String dump;
        try {
            dump = callOffMain(() -> {
                H2Editor editor = new H2Editor(context, fixture);
                editor.open();
                try {
                    H2Editor.Table table = editor.loadTable("PUBLIC", "people");
                    H2Editor.Page page = editor.loadPage(table, "", null, true, 0);
                    return "columns=" + page.columnNames + " rows="
                            + page.rows.stream().map(java.util.Arrays::toString).toList();
                } finally {
                    editor.close();
                }
            });
        } catch (Exception e) {
            dump = "dump failed: " + e;
        }
        throw new AssertionError("Row not found in DB: " + name + " / " + score
                + "; actual: " + dump);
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
        throw new AssertionError("Activity did not begin finishing after OK");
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

    private TextView pollTextView(String text, long timeoutMs) throws Exception {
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

    private void pollTextInDecor(String text, long timeoutMs) throws Exception {
        assertNotNull("Text rendered: " + text, pollTextView(text, timeoutMs));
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
        Thread thread = new Thread(future, "h2-row-form-io");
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
