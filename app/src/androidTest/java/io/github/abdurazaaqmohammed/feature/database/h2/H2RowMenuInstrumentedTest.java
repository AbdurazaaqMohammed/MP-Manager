package io.github.abdurazaaqmohammed.feature.database.h2;

import io.github.abdurazaaqmohammed.ui.database.H2ViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.database.DatabaseRuntimeLibs;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * H2 row context menu (§8.172, #162 H2 remainder): shared BaseDialog
 * construction for the long-press row menu and its delete confirmation.
 * Drives the real viewer on a JDBC-created fixture: menu items asserted,
 * Delete → confirmation Cancel keeps the row, Delete → confirm removes
 * it and the toolbar Save write-back persists the deletion.
 */
@SdkSuppress(minSdkVersion = 29)
public class H2RowMenuInstrumentedTest {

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
        fixtureDir = new File(context.getCacheDir(), "h2-row-menu-fixture");
        deleteTree(fixtureDir);
        assertTrue(fixtureDir.mkdirs());
        DatabaseRuntimeLibs.ensureH2Driver(context);
        File base = new File(fixtureDir, "people");
        try (Connection c = DriverManager.getConnection(
                "jdbc:h2:file:" + base.getAbsolutePath(), "sa", "");
             Statement s = c.createStatement()) {
            s.execute("CREATE TABLE people(id INT PRIMARY KEY, name VARCHAR(64))");
            s.execute("INSERT INTO people VALUES(1, 'ada')");
            s.execute("INSERT INTO people VALUES(2, 'grace')");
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

    @Test public void rowMenuDeleteCancelAndConfirm() throws Exception {
        pollTextInDecor("grace", 30_000);

        // Cancel path: row survives.
        View confirm = openDeleteConfirmation();
        TextView message = confirm.findViewById(android.R.id.message);
        assertNotNull("Delete confirmation message present", message);
        assertEquals("Delete confirmation message",
                context.getString(R.string.database_delete_row_message),
                message.getText().toString());
        clickButton(confirm, android.R.id.button2);
        assertTrue("Confirmation dismissed on Cancel",
                pollDialog(context.getString(R.string.database_delete_row_title), 5_000) == null);
        pollTextInDecor("grace", 10_000);

        // Confirm path: row deleted, write-back persists.
        View confirm2 = openDeleteConfirmation();
        View deleteButton = confirm2.findViewById(android.R.id.button1);
        assertNotNull("Delete button present", deleteButton);
        assertEquals("Delete button label",
                context.getString(R.string.database_delete_row),
                ((TextView) deleteButton).getText().toString());
        clickButton(confirm2, android.R.id.button1);
        assertTrue("Confirmation dismissed on Delete",
                pollDialog(context.getString(R.string.database_delete_row_title), 5_000) == null);
        pollTextAbsent("grace", 15_000);
        clickSaveButton();
        // Reopening the fixture read-write during save can invalidate its fingerprint.
        awaitSavedDialogAndDismiss();
        pollDatabaseNameAbsent("grace", 30_000);
        pollDatabaseNamePresent("ada", 15_000);
    }

    /**
     * Search field (§8.173): MpFields outlined construction preserves hint,
     * start search icon and clear-text end icon; typing filters the grid
     * (no-match hides rows) and clearing restores them.
     */
    @Test public void searchFieldFiltersRowsAndPreservesIcons() throws Exception {
        com.google.android.material.textfield.TextInputLayout search =
                pollSearchLayout(30_000);
        assertNotNull("Search field present", search);
        assertEquals("Search hint",
                context.getString(R.string.sqlite_search_hint),
                search.getHint() == null ? null : search.getHint().toString());
        assertEquals("Search field outlined",
                com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE,
                search.getBoxBackgroundMode());
        assertNotNull("Search start icon preserved", search.getStartIconDrawable());
        assertEquals("Clear-text end icon preserved",
                com.google.android.material.textfield.TextInputLayout.END_ICON_CLEAR_TEXT,
                search.getEndIconMode());
        assertTrue("Search edit is TextInputEditText",
                search.getEditText() instanceof
                        com.google.android.material.textfield.TextInputEditText);

        pollTextInDecor("ada", 15_000);
        instrumentation.runOnMainSync(() -> search.getEditText().setText("grace"));
        pollTextInDecor("grace", 15_000);
        pollTextAbsent("ada", 15_000);

        instrumentation.runOnMainSync(() -> search.getEditText().setText("zzz-no-match"));
        pollTextAbsent("grace", 15_000);

        instrumentation.runOnMainSync(() -> search.getEditText().setText(""));
        pollTextInDecor("ada", 15_000);
        pollTextInDecor("grace", 15_000);
    }

    /** H2 chrome (§8.187): selected app font reaches status text and freshly rendered headers. */
    @Test public void programmaticChromeTextUsesAppFont() throws Exception {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String originalFont = prefs.getString(AppFont.PREF_KEY, null);
        File fontFile = new File(fixtureDir, "chrome-font.ttf");
        try {
            prefs.edit().remove(AppFont.PREF_KEY).commit();
            relaunchFixtureHost();
            pollTextInDecor("ada", 30_000);
            pollTextInDecor("grace", 15_000);
            assertChromeTypefaces(Typeface.DEFAULT, Typeface.DEFAULT_BOLD);

            try (java.io.InputStream in = context.getAssets().open("fonts/mono.ttf");
                 java.io.OutputStream out = java.nio.file.Files.newOutputStream(fontFile.toPath())) {
                in.transferTo(out);
            }
            prefs.edit().putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit();
            relaunchFixtureHost();
            pollTextInDecor("ada", 30_000);
            pollTextInDecor("grace", 15_000);
            Typeface selected = AppFont.typeface(host);
            assertNotNull("Fixture app font loaded", selected);
            assertTrue("Fixture font differs from system default",
                    !Typeface.DEFAULT.equals(selected));
            Typeface selectedBold = Typeface.create(selected, Typeface.BOLD);
            assertChromeTypefaces(selected, selectedBold);

            // A filter rebuilds the headers and makes the empty-state text visible.
            com.google.android.material.textfield.TextInputLayout search = pollSearchLayout(10_000);
            assertNotNull("Search field present", search);
            instrumentation.runOnMainSync(() -> search.getEditText().setText("zzz-no-match"));
            pollTextInDecor(context.getString(R.string.database_no_rows), 15_000);
            assertChromeTypefaces(selected, selectedBold);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Filtered grid has no rows",
                        0, viewerField("dataTable", TableLayout.class).getChildCount());
                assertTrue("Empty state shown", viewerField("emptyView", TextView.class).isShown());
            });

            instrumentation.runOnMainSync(() -> search.getEditText().setText(""));
            pollTextInDecor("ada", 15_000);
            pollTextInDecor("grace", 15_000);
            assertChromeTypefaces(selected, selectedBold);
        } finally {
            if (originalFont == null) prefs.edit().remove(AppFont.PREF_KEY).commit();
            else prefs.edit().putString(AppFont.PREF_KEY, originalFont).commit();
            //noinspection ResultOfMethodCallIgnored
            fontFile.delete();
        }
    }

    private void assertChromeTypefaces(Typeface regular, Typeface bold) {
        instrumentation.runOnMainSync(() -> {
            for (String name : new String[]{"infoView", "readonlyView", "emptyView"}) {
                assertEquals(name + " follows selected app font",
                        regular, viewerField(name, TextView.class).getTypeface());
            }
            TableLayout headers = viewerField("headerTable", TableLayout.class);
            assertEquals("Header row rendered", 1, headers.getChildCount());
            TableRow header = (TableRow) headers.getChildAt(0);
            assertEquals("Both column headers rendered", 2, header.getChildCount());
            for (int i = 0; i < header.getChildCount(); i++) {
                Typeface actual = ((TextView) header.getChildAt(i)).getTypeface();
                assertEquals("Column header follows selected bold font", bold, actual);
                assertEquals("Column header keeps bold style", Typeface.BOLD, actual.getStyle());
            }
            assertSame("Pager keeps intentional monospace",
                    Typeface.MONOSPACE, viewerField("pageView", TextView.class).getTypeface());
            TableLayout data = viewerField("dataTable", TableLayout.class);
            for (int r = 0; r < data.getChildCount(); r++) {
                TableRow row = (TableRow) data.getChildAt(r);
                for (int c = 0; c < row.getChildCount(); c++) {
                    assertSame("Data cell keeps intentional monospace",
                            Typeface.MONOSPACE, ((TextView) row.getChildAt(c)).getTypeface());
                }
            }
        });
    }

    private <T extends View> T viewerField(String name, Class<T> type) {
        try {
            java.lang.reflect.Field field = H2ViewerActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return type.cast(field.get(host));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void relaunchFixtureHost() {
        instrumentation.runOnMainSync(() -> host.finish());
        instrumentation.waitForIdleSync();
        Intent intent = new Intent(context, H2ViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(H2ViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(H2ViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath());
        host = (H2ViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    private com.google.android.material.textfield.TextInputLayout pollSearchLayout(
            long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String hint = context.getString(R.string.sqlite_search_hint);
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<com.google.android.material.textfield.TextInputLayout> found =
                    new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findLayoutByHint(decor, hint));
            });
            if (found.get() != null) return found.get();
            Thread.sleep(250);
        }
        return null;
    }

    private static com.google.android.material.textfield.TextInputLayout findLayoutByHint(
            View view, String hint) {
        if (view instanceof com.google.android.material.textfield.TextInputLayout layout
                && layout.getHint() != null && hint.contentEquals(layout.getHint())) {
            return layout;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                com.google.android.material.textfield.TextInputLayout found =
                        findLayoutByHint(group.getChildAt(i), hint);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View openDeleteConfirmation() throws Exception {
        TextView cell = pollTextView("grace", 30_000);
        assertNotNull("Grace cell rendered", cell);
        AtomicReference<Boolean> longClicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            View current = cell;
            while (current != null && !longClicked.get()) {
                if (current instanceof TableRow) {
                    longClicked.set(current.performLongClick());
                }
                current = current.getParent() instanceof View parent ? parent : null;
            }
        });
        assertTrue("Row long-click dispatched", Boolean.TRUE.equals(longClicked.get()));
        instrumentation.waitForIdleSync();

        View menu = pollDialog(context.getString(R.string.database_row_actions), 30_000);
        assertNotNull("Row menu shown", menu);
        ListView list = find(menu, ListView.class);
        assertNotNull("Row menu list present", list);
        List<String> items = new ArrayList<>();
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < list.getAdapter().getCount(); i++) {
                items.add(String.valueOf(list.getAdapter().getItem(i)));
            }
        });
        assertEquals("Row menu items",
                java.util.Arrays.asList(
                        context.getString(R.string.database_edit_row),
                        context.getString(R.string.database_delete_row)),
                items);
        int deleteIndex = items.indexOf(context.getString(R.string.database_delete_row));
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(deleteIndex, null, list), deleteIndex,
                list.getAdapter().getItemId(deleteIndex)));
        instrumentation.waitForIdleSync();
        View confirm = pollDialog(
                context.getString(R.string.database_delete_row_title), 30_000);
        assertNotNull("Delete confirmation shown", confirm);
        return confirm;
    }

    private void awaitSavedDialogAndDismiss() throws Exception {
        String title = context.getString(R.string.database_saved);
        View saved = pollDialog(title, 30_000);
        assertNotNull("Saved confirmation shown after delete save", saved);
        clickButton(saved, android.R.id.button1);
        assertTrue("Saved confirmation dismissed on OK", pollDialog(title, 5_000) == null);
    }

    private void pollDatabaseNamePresent(String expected, long timeoutMs)
            throws Exception {
        pollDatabaseName(expected, true, timeoutMs);
    }

    private void pollDatabaseNameAbsent(String expected, long timeoutMs)
            throws Exception {
        pollDatabaseName(expected, false, timeoutMs);
    }

    private void pollDatabaseName(String expected, boolean present, long timeoutMs)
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
                        for (String[] row : page.rows) {
                            if (expected.equals(row[nameIdx])) return true;
                        }
                        return false;
                    } finally {
                        editor.close();
                    }
                });
                if (Boolean.TRUE.equals(found) == present) return;
            } catch (Exception ignored) {
                // Reload/write-back still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Database name presence mismatch: " + expected
                + " present=" + present);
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

    private void pollTextAbsent(String text, long timeoutMs) throws Exception {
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
        Thread thread = new Thread(future, "h2-row-menu-io");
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
