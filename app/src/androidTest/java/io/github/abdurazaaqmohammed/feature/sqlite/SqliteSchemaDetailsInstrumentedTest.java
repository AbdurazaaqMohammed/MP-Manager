package io.github.abdurazaaqmohammed.feature.sqlite;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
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
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.google.android.material.tabs.TabLayout;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * SQLite schema details dialog (§8.165, #162 schema surface): shared
 * BaseDialog construction with builder-context content. Drives the real
 * schema browser on a fixture database: table chevron opens details
 * (type/fields/definition SQL asserted), Copy SQL lands on the clipboard,
 * and the Indexes tab row opens index details (unique/origin/columns).
 */
@SdkSuppress(minSdkVersion = 29)
public class SqliteSchemaDetailsInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SqliteSchemaActivity host;
    private File fixture;
    private File fixtureDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixtureDir = new File(context.getCacheDir(), "sqlite-schema-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "people.db");
        if (fixture.exists()) fixture.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(fixture, null);
        db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT NOT NULL)");
        db.execSQL("CREATE INDEX idx_people_name ON people(name)");
        db.execSQL("INSERT INTO people (id, name) VALUES (1, 'ada')");
        db.close();

        Intent intent = new Intent(context, SqliteSchemaActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(SqliteSchemaActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteSchemaActivity.EXTRA_DISPLAY_NAME, "people.db");
        host = (SqliteSchemaActivity) instrumentation.startActivitySync(intent);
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

    @Test public void tableAndIndexDetailsDialogsRenderAndCopySql()
            throws Exception {
        // Table row chevron → details dialog.
        View chevron = pollChevronFor("people", 30_000);
        assertNotNull("People row chevron present", chevron);
        instrumentation.runOnMainSync(chevron::performClick);
        instrumentation.waitForIdleSync();

        View dialog = pollDialog("people", 30_000);
        assertNotNull("Table details dialog shown", dialog);
        assertTrue("Type value shown", dialogHasText(dialog, "TABLE"));
        assertTrue("Fields list shown", dialogHasText(dialog, "name  TEXT"));
        assertTrue("NOT NULL marker shown", dialogHasText(dialog, "NOT NULL"));
        assertTrue("Definition heading shown",
                dialogHasText(dialog, context.getString(R.string.sqlite_table_definition)));
        assertTrue("Definition SQL shown", dialogHasText(dialog, "CREATE TABLE"));

        // Copy SQL (neutral) → clipboard, dialog dismisses.
        clickButton(dialog, android.R.id.button3);
        String clipped = callOffMain(() -> {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(
                    Context.CLIPBOARD_SERVICE);
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return "";
            CharSequence text = clip.getItemAt(0).getText();
            return text == null ? "" : text.toString();
        });
        assertTrue("Clipboard holds CREATE TABLE: " + clipped,
                clipped.contains("CREATE TABLE"));
        assertTrue("Details dialog dismissed after Copy SQL",
                pollDialog("people", 5_000) == null);

        // Indexes tab → index row chevron → index details.
        selectTab(2);
        assertNotNull("Index row rendered", pollTextView("idx_people_name", 30_000));
        View indexChevron = pollChevronFor("idx_people_name", 30_000);
        assertNotNull("Index row chevron present", indexChevron);
        instrumentation.runOnMainSync(indexChevron::performClick);
        instrumentation.waitForIdleSync();
        View indexDialog = pollDialog("idx_people_name", 30_000);
        assertNotNull("Index details dialog shown", indexDialog);
        assertTrue("Unique label shown",
                dialogHasText(indexDialog, context.getString(R.string.sqlite_index_unique)));
        assertTrue("Index type shown", dialogHasText(indexDialog, "INDEX"));
        assertTrue("Index columns shown", dialogHasText(indexDialog, "name"));

        clickButton(indexDialog, android.R.id.button1);
        assertTrue("Index dialog dismissed on Close",
                pollDialog("idx_people_name", 5_000) == null);
    }

    /**
     * Search field (§8.166): MpFields outlined construction preserves hint,
     * start search icon and clear-text end icon; typing filters the list
     * (no-match empty state) and clearing restores the rows.
     */
    @Test public void searchFieldFiltersListAndPreservesIcons() throws Exception {
        com.google.android.material.textfield.TextInputLayout search =
                pollSearchLayout(30_000);
        assertNotNull("Search field present", search);
        assertEquals("Search hint",
                context.getString(R.string.sqlite_schema_search),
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

        assertNotNull("People row initially listed", pollTextView("people", 15_000));

        instrumentation.runOnMainSync(() -> search.getEditText().setText("zzz-no-match"));
        pollTextView(context.getString(R.string.sqlite_no_matches), 15_000);
        pollAbsentExact("people", 10_000);

        instrumentation.runOnMainSync(() -> search.getEditText().setText("peop"));
        assertNotNull("People row back on matching query", pollTextView("people", 15_000));
    }

    private com.google.android.material.textfield.TextInputLayout pollSearchLayout(
            long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String hint = context.getString(R.string.sqlite_schema_search);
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

    private void pollAbsentExact(String text, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> present = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                present.set(findTextViewExact(decor, text) != null);
            });
            if (Boolean.FALSE.equals(present.get())) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Text still present: " + text);
    }

    private void selectTab(int index) throws Exception {
        instrumentation.runOnMainSync(() -> {
            TabLayout tabs = find(host.getWindow().getDecorView(), TabLayout.class);
            assertNotNull("Tabs present", tabs);
            TabLayout.Tab tab = tabs.getTabAt(index);
            assertNotNull("Tab present: " + index, tab);
            tab.select();
        });
        instrumentation.waitForIdleSync();
    }

    private View pollChevronFor(String objectName, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String detailsDescription = context.getString(R.string.sqlite_details);
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                TextView nameView = findTextViewExact(decor, objectName);
                View current = nameView;
                while (current != null && found.get() == null) {
                    if (current.getParent() instanceof ViewGroup group) {
                        View chevron = findByContentDescription(group, detailsDescription);
                        if (chevron != null && chevron != nameView) {
                            found.set(chevron);
                        }
                    }
                    current = current.getParent() instanceof View parent ? parent : null;
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(250);
        }
        return null;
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
        Thread thread = new Thread(future, "sqlite-schema-io");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
    }
}
