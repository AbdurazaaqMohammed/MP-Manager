package io.github.abdurazaaqmohammed.feature.database.h2;

import io.github.abdurazaaqmohammed.ui.database.H2ViewerActivity;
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
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicReference;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.database.DatabaseRuntimeLibs;

/**
 * H2 SQL console dialogs (§8.170, #162 H2 remainder): shared BaseDialog
 * construction with an MpFields outlined query field in builder context.
 * Drives the real viewer on a JDBC-created fixture: SELECT renders a
 * result dialog, empty SQL shows feedback, and invalid SQL lands on the
 * migrated error dialog.
 */
@SdkSuppress(minSdkVersion = 29)
public class H2SqlConsoleInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private H2ViewerActivity host;
    private File fixture;
    private File fixtureDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixtureDir = new File(context.getCacheDir(), "h2-sql-console-fixture");
        deleteTree(fixtureDir);
        assertTrue(fixtureDir.mkdirs());
        DatabaseRuntimeLibs.ensureH2Driver(context);
        File base = new File(fixtureDir, "people");
        try (Connection c = DriverManager.getConnection(
                "jdbc:h2:file:" + base.getAbsolutePath(), "sa", "");
             Statement s = c.createStatement()) {
            s.execute("CREATE TABLE people(id INT PRIMARY KEY, name VARCHAR(64))");
            s.execute("INSERT INTO people VALUES(1, 'ada')");
        }
        fixture = new File(fixtureDir, "people.mv.db");
        assertTrue("H2 fixture created", fixture.isFile());

        Intent intent = new Intent(context, H2ViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(H2ViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(H2ViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath());
        host = (H2ViewerActivity) instrumentation.startActivitySync(intent);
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

    @Test public void sqlConsoleRunEmptyAndErrorPaths() throws Exception {
        pollTextInDecor("ada", 30_000);

        // SELECT run → result dialog.
        View dialog = openSqlDialog();
        TextInputLayout layout = find(dialog, TextInputLayout.class);
        assertNotNull("Query outlined field present", layout);
        assertEquals("Query field outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE,
                layout.getBoxBackgroundMode());
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        assertNotNull("Query edit present", input);
        assertSame("Monospace query typeface", Typeface.MONOSPACE, input.getTypeface());
        assertTrue("Query min lines preserved: " + input.getMinLines(),
                input.getMinLines() >= 4);

        instrumentation.runOnMainSync(() -> input.setText("SELECT name FROM people"));
        View runButton = dialog.findViewById(android.R.id.button1);
        assertNotNull("Run button present", runButton);
        assertEquals("Run button label", context.getString(R.string.database_run),
                ((TextView) runButton).getText().toString());
        clickButton(dialog, android.R.id.button1);

        View result = pollDialog(context.getString(R.string.database_query_result), 30_000);
        assertNotNull("Query result dialog shown", result);
        assertTrue("Result grid shows ada", dialogHasText(result, "ada"));
        assertTrue("Result header shows NAME", dialogHasText(result, "NAME"));
        clickButton(result, android.R.id.button1);
        assertTrue("Result dialog dismissed on OK",
                pollDialog(context.getString(R.string.database_query_result), 5_000) == null);

        // Empty SQL → feedback (unanchored Toast: this layout has no
        // bottom bar, so no Snackbar text lands in the decor to poll),
        // dialog dismissed by framework.
        View emptyDialog = openSqlDialog();
        clickButton(emptyDialog, android.R.id.button1);
        Thread.sleep(400);
        assertTrue("Activity still alive after empty-SQL feedback", !host.isDestroyed());
        assertTrue("SQL dialog dismissed on empty run",
                pollDialog(context.getString(R.string.sqlite_sql), 5_000) == null);

        // Invalid SQL → migrated error dialog.
        View errorDialog = openSqlDialog();
        TextInputLayout errorLayout = find(errorDialog, TextInputLayout.class);
        assertNotNull("Query field present again", errorLayout);
        instrumentation.runOnMainSync(() ->
                errorLayout.getEditText().setText("SELEC oops FROM people"));
        clickButton(errorDialog, android.R.id.button1);
        View error = pollDialog(context.getString(R.string.database_h2_title), 30_000);
        assertNotNull("SQL error dialog shown", error);
        TextView errorMessage = error.findViewById(android.R.id.message);
        assertNotNull("SQL error message present", errorMessage);
        assertTrue("SQL error message non-empty",
                errorMessage.getText().length() > 0);
        clickButton(error, android.R.id.button1);
        assertTrue("Error dialog dismissed on OK",
                pollDialog(context.getString(R.string.database_h2_title), 5_000) == null);
    }

    /**
     * Save-flow dialogs (§8.171): dirty via SQL UPDATE, toolbar Save shows
     * the non-cancelable saving dialog (collector thread polls for its
     * title during the fast save) then the migrated Saved dialog;
     * write-back verified in DB. A second dirty edit + toolbar back shows
     * the leave confirmation — Keep editing retains dirty state, Discard
     * initiates finish.
     */
    @Test public void saveFlowProgressSavedAndDiscardConfirmation() throws Exception {
        runSql("UPDATE people SET name = 'ada2' WHERE id = 1");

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
        }, "h2-saving-collector");
        collector.start();
        try {
            clickSaveButton();
            View saved = pollDialog(context.getString(R.string.database_saved), 30_000);
            assertNotNull("Saved dialog shown", saved);
            TextView savedMessage = saved.findViewById(android.R.id.message);
            assertNotNull("Saved message present", savedMessage);
            assertTrue("Saved message non-empty",
                    savedMessage.getText().length() > 0);
            clickButton(saved, android.R.id.button1);
            assertTrue("Saved dialog dismissed on OK",
                    pollDialog(context.getString(R.string.database_saved), 5_000) == null);
        } finally {
            stop.set(true);
            collector.join(5_000);
        }
        assertTrue("Saving progress dialog appeared during save", seenSaving.get());
        pollDatabaseName("ada2", 15_000);

        // Dirty again → leave confirmation → Keep editing retains dirty.
        runSql("UPDATE people SET name = 'ada3' WHERE id = 1");
        assertTrue("Dirty save enabled after second update", pollSaveEnabled(15_000));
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

    private void runSql(String sql) throws Exception {
        View dialog = openSqlDialog();
        TextInputLayout layout = find(dialog, TextInputLayout.class);
        assertNotNull("Query field present", layout);
        instrumentation.runOnMainSync(() -> layout.getEditText().setText(sql));
        clickButton(dialog, android.R.id.button1);
        View result = pollDialog(context.getString(R.string.database_query_result), 30_000);
        assertNotNull("Query result dialog shown", result);
        clickButton(result, android.R.id.button1);
        assertTrue("Result dialog dismissed",
                pollDialog(context.getString(R.string.database_query_result), 5_000) == null);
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

    private void pollDatabaseName(String expected, long timeoutMs) throws Exception {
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

    private <T> T callOffMain(java.util.concurrent.Callable<T> task) throws Exception {
        java.util.concurrent.FutureTask<T> future = new java.util.concurrent.FutureTask<>(task);
        Thread thread = new Thread(future, "h2-save-flow-io");
        thread.start();
        return future.get(30, java.util.concurrent.TimeUnit.SECONDS);
    }

    private View openSqlDialog() throws Exception {
        View sqlButton = pollByContentDescription(
                context.getString(R.string.sqlite_sql), 30_000);
        assertNotNull("SQL console button present", sqlButton);
        instrumentation.runOnMainSync(sqlButton::performClick);
        instrumentation.waitForIdleSync();
        View dialog = pollDialog(context.getString(R.string.sqlite_sql), 30_000);
        assertNotNull("SQL console dialog shown", dialog);
        return dialog;
    }

    private boolean dialogHasText(View dialog, String needle) {
        AtomicReference<Boolean> found = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() ->
                found.set(findTextViewContaining(dialog, needle) != null));
        return Boolean.TRUE.equals(found.get());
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
