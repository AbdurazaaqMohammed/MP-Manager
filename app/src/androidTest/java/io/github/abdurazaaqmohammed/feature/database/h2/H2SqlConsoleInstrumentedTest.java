package io.github.abdurazaaqmohammed.feature.database.h2;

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

        // Empty SQL → feedback, dialog dismissed by framework.
        View emptyDialog = openSqlDialog();
        clickButton(emptyDialog, android.R.id.button1);
        pollTextInDecor(context.getString(R.string.database_enter_sql), 15_000);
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
