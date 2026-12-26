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
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * SQLite restore-points dialogs (§8.164, #162 import/restore residue):
 * shared BaseDialog construction via DialogUtil.showHorizontal for both the
 * backup-picker list and the restore confirmation. Drives the real viewer:
 * no-backups feedback first, then a created .bak restore point is listed,
 * Cancel leaves the database untouched, and confirming Restore replaces
 * the original file (verified via the reloaded grid + engine read).
 * Import dispatch shares the tools menu path covered in §8.162.
 */
@SdkSuppress(minSdkVersion = 29)
public class SqliteRestorePointsInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SqliteViewerActivity host;
    private File fixture;
    private File backup;
    private File fixtureDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixtureDir = new File(context.getCacheDir(), "sqlite-restore-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "people.db");
        backup = new File(fixtureDir, "people.db.bak");
        if (fixture.exists()) fixture.delete();
        if (backup.exists()) backup.delete();
        createDatabase(fixture, "ada");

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
        deleteTree(fixtureDir);
    }

    @Test public void restorePointsListConfirmCancelAndConfirm() throws Exception {
        String restoreTitle = context.getString(R.string.sqlite_restore_title);

        // No backups yet: feedback, no dialog.
        openToolsMenu();
        clickToolsItem(5, context.getString(R.string.sqlite_restore_backup));
        pollTextView(context.getString(R.string.sqlite_no_backups), 15_000);
        assertTrue("No restore dialog without backups",
                pollDialog(restoreTitle, 2_000) == null);

        // Create the restore point beside the original.
        File source = new File(fixtureDir, "backup-source.db");
        createDatabase(source, "restored-row");
        try (InputStream in = Files.newInputStream(source.toPath());
             OutputStream out = Files.newOutputStream(backup.toPath())) {
            in.transferTo(out);
        }
        assertTrue(backup.setLastModified(System.currentTimeMillis()));

        // List → confirm → Cancel: database untouched.
        openToolsMenu();
        clickToolsItem(5, context.getString(R.string.sqlite_restore_backup));
        View listDialog = pollDialog(restoreTitle, 30_000);
        assertNotNull("Restore-points list shown", listDialog);
        ListView list = find(listDialog, ListView.class);
        assertNotNull("Restore list present", list);
        AtomicReference<String> firstLabel = new AtomicReference<>("");
        instrumentation.runOnMainSync(() ->
                firstLabel.set(String.valueOf(list.getAdapter().getItem(0))));
        assertTrue("Backup label shows name: " + firstLabel.get(),
                firstLabel.get().contains("people.db.bak"));
        clickListItem(list, 0);

        View confirm = pollDialog(restoreTitle, 30_000);
        assertNotNull("Restore confirmation shown", confirm);
        TextView message = confirm.findViewById(android.R.id.message);
        assertNotNull("Restore confirmation message present", message);
        assertEquals("Restore confirmation message",
                context.getString(R.string.sqlite_restore_message, backup.getName()),
                message.getText().toString());
        clickButton(confirm, android.R.id.button2);
        assertTrue("Confirmation dismissed on Cancel",
                pollDialog(restoreTitle, 5_000) == null);
        pollDatabaseName("ada", 15_000);

        // List → confirm → Restore: original replaced, grid reloads.
        openToolsMenu();
        clickToolsItem(5, context.getString(R.string.sqlite_restore_backup));
        View listDialog2 = pollDialog(restoreTitle, 30_000);
        assertNotNull("Restore-points list shown again", listDialog2);
        ListView list2 = find(listDialog2, ListView.class);
        assertNotNull("Restore list present again", list2);
        clickListItem(list2, 0);
        View confirm2 = pollDialog(restoreTitle, 30_000);
        assertNotNull("Restore confirmation shown again", confirm2);
        View restoreButton = confirm2.findViewById(android.R.id.button1);
        assertNotNull("Restore button present", restoreButton);
        assertEquals("Restore button label",
                context.getString(R.string.sqlite_restore_backup),
                ((TextView) restoreButton).getText().toString());
        clickButton(confirm2, android.R.id.button1);
        assertTrue("Confirmation dismissed on Restore",
                pollDialog(restoreTitle, 5_000) == null);
        pollDatabaseName("restored-row", 30_000);
        pollTextView("restored-row", 15_000);
    }

    private void openToolsMenu() throws Exception {
        View toolsButton = pollByContentDescription(
                context.getString(R.string.sqlite_tools), 30_000);
        assertNotNull("Tools button present", toolsButton);
        instrumentation.runOnMainSync(toolsButton::performClick);
        instrumentation.waitForIdleSync();
    }

    private void clickToolsItem(int position, String expectedLabel) throws Exception {
        View menu = pollDialog(context.getString(R.string.sqlite_tools), 30_000);
        assertNotNull("Tools menu shown", menu);
        ListView list = find(menu, ListView.class);
        assertNotNull("Tools list present", list);
        assertEquals("Tools item label at " + position, expectedLabel,
                String.valueOf(list.getAdapter().getItem(position)));
        clickListItem(list, position);
    }

    private void clickListItem(ListView list, int position) throws Exception {
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(position, null, list), position,
                list.getAdapter().getItemId(position)));
        instrumentation.waitForIdleSync();
    }

    private void pollDatabaseName(String expected, long timeoutMs) throws Exception {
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
                        for (SqliteEditor.Cell[] row : page.rows) {
                            if (expected.equals(row[nameIdx].text)) return true;
                        }
                        return false;
                    } finally {
                        editor.close();
                    }
                });
                if (Boolean.TRUE.equals(found)) return;
            } catch (Exception ignored) {
                // Restore/reload still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Database row not found: " + expected);
    }

    private void createDatabase(File file, String name) {
        if (file.exists()) file.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT)");
        db.execSQL("INSERT INTO people (id, name) VALUES (1, '" + name + "')");
        db.close();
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

    private <T> T callOffMain(java.util.concurrent.Callable<T> task) throws Exception {
        FutureTask<T> future = new FutureTask<>(task);
        Thread thread = new Thread(future, "sqlite-restore-io");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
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
