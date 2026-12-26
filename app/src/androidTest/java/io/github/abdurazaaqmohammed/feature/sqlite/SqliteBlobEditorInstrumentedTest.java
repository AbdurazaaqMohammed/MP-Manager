package io.github.abdurazaaqmohammed.feature.sqlite;

import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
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
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * SQLite BLOB editor (§8.159, #162 blob residue): shared BaseDialog
 * construction with an MpFields outlined hex field in builder context.
 * Drives the real viewer on a fixture BLOB cell (seeded hex, helper text,
 * monospace input; invalid hex keep-open with field error; valid hex saves
 * through applyCell + toolbar write-back verified in DB), plus the
 * reflective too-large branch dialog with its formatted size message.
 */
@SdkSuppress(minSdkVersion = 29)
public class SqliteBlobEditorInstrumentedTest {

    private static final int MAX_BLOB_EDIT = 256 * 1024;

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
        fixtureDir = new File(context.getCacheDir(), "sqlite-blob-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "people.db");
        if (fixture.exists()) fixture.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(fixture, null);
        db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT, photo BLOB)");
        db.execSQL("INSERT INTO people (id, name, photo) VALUES (1, 'ada', x'00ff10')");
        db.execSQL("INSERT INTO people (id, name, photo) VALUES (2, 'grace', NULL)");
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

    @Test public void blobHexEditorValidationSaveAndTooLargeBranch()
            throws Exception {
        TextView blobCell = pollTextView("[BLOB", 30_000);
        assertNotNull("BLOB cell rendered with blob placeholder", blobCell);
        instrumentation.runOnMainSync(blobCell::performClick);
        instrumentation.waitForIdleSync();

        String expectedTitle = context.getString(R.string.sqlite_edit_cell, "photo");
        View dialog = pollDialog(expectedTitle, 30_000);
        assertNotNull("BLOB editor dialog shown", dialog);

        TextInputLayout layout = find(dialog, TextInputLayout.class);
        assertNotNull("Hex outlined field present", layout);
        assertEquals("Hex field outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE,
                layout.getBoxBackgroundMode());
        assertEquals("Hex helper text",
                context.getString(R.string.sqlite_blob_bytes, 3),
                layout.getHelperText() == null ? null : layout.getHelperText().toString());
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        assertNotNull("Hex input present", input);
        assertEquals("Hex seeded from blob bytes", "00ff10",
                input.getText().toString());
        assertSame("Monospace input typeface", Typeface.MONOSPACE, input.getTypeface());

        // Invalid hex: keep-open with field error.
        instrumentation.runOnMainSync(() -> input.setText("zz"));
        clickButton(dialog, android.R.id.button1);
        pollError(layout, context.getString(R.string.sqlite_invalid_hex), 15_000);
        assertNotNull("Dialog stays open on invalid hex",
                pollDialog(expectedTitle, 3_000));

        // Valid hex: dismisses, applies, write-back persists.
        instrumentation.runOnMainSync(() -> input.setText("deadbeef"));
        clickButton(dialog, android.R.id.button1);
        assertTrue("Dialog dismissed after valid hex save",
                pollDialog(expectedTitle, 5_000) == null);
        clickSaveButton();
        pollDatabaseBlob(new byte[]{
                (byte) 0xde, (byte) 0xad, (byte) 0xbe, (byte) 0xef}, 30_000);

        // Too-large branch (reflective; a >256KiB cell drive is disproportionate).
        showTooLargeDialog();
        View largeDialog = pollDialog(expectedTitle, 30_000);
        assertNotNull("Too-large dialog shown", largeDialog);
        TextView message = largeDialog.findViewById(android.R.id.message);
        assertNotNull("Too-large message present", message);
        assertEquals("Too-large message",
                context.getString(R.string.sqlite_blob_too_large,
                        SqliteSqlUtils.formatBytes(MAX_BLOB_EDIT + 1),
                        SqliteSqlUtils.formatBytes(MAX_BLOB_EDIT)),
                message.getText().toString());
        View setNull = largeDialog.findViewById(android.R.id.button1);
        assertNotNull("Set-NULL positive present", setNull);
        assertEquals("Positive label is type-null string",
                context.getString(R.string.sqlite_type_null),
                ((TextView) setNull).getText().toString());
        clickButton(largeDialog, android.R.id.button2);
        assertTrue("Too-large dialog dismissed on Cancel",
                pollDialog(expectedTitle, 5_000) == null);
    }

    private void showTooLargeDialog() throws Exception {
        Object[] refAndColumn = callOffMain(() -> {
            SqliteEditor editor = new SqliteEditor(fixture);
            editor.open();
            try {
                SqliteEditor.TableInfo table = editor.loadTable("people");
                SqliteEditor.Page page = editor.loadPage(table, "", null, true, 0);
                return new Object[]{page.keys.get(0), page.rows.get(0),
                        page.columnNames, table.column("photo")};
            } finally {
                editor.close();
            }
        });
        Class<?> refClass = Class.forName(
                "io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity$RowKeyRef");
        Constructor<?> ctor = refClass.getDeclaredConstructor(
                SqliteEditor.RowKey.class, SqliteEditor.Cell[].class, List.class);
        ctor.setAccessible(true);
        Object reference = ctor.newInstance(refAndColumn[0], refAndColumn[1], refAndColumn[2]);
        Method showBlob = SqliteViewerActivity.class.getDeclaredMethod(
                "showBlobDialog", refClass, SqliteEditor.Column.class, byte[].class);
        showBlob.setAccessible(true);
        byte[] tooLarge = new byte[MAX_BLOB_EDIT + 1];
        instrumentation.runOnMainSync(() -> {
            try {
                showBlob.invoke(host, reference, refAndColumn[3], tooLarge);
            } catch (Exception e) {
                throw new AssertionError("showBlobDialog failed", e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void pollDatabaseBlob(byte[] expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                Boolean matches = callOffMain(() -> {
                    SqliteEditor editor = new SqliteEditor(fixture);
                    editor.open();
                    try {
                        SqliteEditor.TableInfo table = editor.loadTable("people");
                        SqliteEditor.Page page = editor.loadPage(table, "", null, true, 0);
                        byte[] blob = editor.readBlob(table, page.keys.get(0), "photo");
                        return java.util.Arrays.equals(expected, blob);
                    } finally {
                        editor.close();
                    }
                });
                if (Boolean.TRUE.equals(matches)) return;
            } catch (Exception ignored) {
                // Write-back still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Database blob did not become "
                + SqliteSqlUtils.hex(expected));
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

    private void pollError(TextInputLayout layout, String expected, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        CharSequence seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<CharSequence> current = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> current.set(layout.getError()));
            seen = current.get();
            if (expected.contentEquals(seen == null ? "" : seen)) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Field error not shown; seen: " + seen);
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
        Thread thread = new Thread(future, "sqlite-blob-io");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
    }
}
