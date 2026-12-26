package io.github.abdurazaaqmohammed.feature.database.h2;

import io.github.abdurazaaqmohammed.ui.database.H2ViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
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
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.database.DatabaseRuntimeLibs;

/**
 * H2 table picker (§8.169, #162 H2 remainder): shared BaseDialog
 * construction via DialogUtil.showHorizontal. Drives the real viewer on a
 * two-table fixture: picker lists both tables, selecting the non-current
 * one updates the table button and renders its rows, and dismissing the
 * picker without a selection leaves the current table unchanged.
 */
@SdkSuppress(minSdkVersion = 29)
public class H2TablePickerInstrumentedTest {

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
        fixtureDir = new File(context.getCacheDir(), "h2-table-picker-fixture");
        deleteTree(fixtureDir);
        assertTrue(fixtureDir.mkdirs());
        DatabaseRuntimeLibs.ensureH2Driver(context);
        File base = new File(fixtureDir, "people");
        try (Connection c = DriverManager.getConnection(
                "jdbc:h2:file:" + base.getAbsolutePath(), "sa", "");
             Statement s = c.createStatement()) {
            s.execute("CREATE TABLE people(id INT PRIMARY KEY, name VARCHAR(64))");
            s.execute("INSERT INTO people VALUES(1, 'ada')");
            s.execute("CREATE TABLE pets(id INT PRIMARY KEY, name VARCHAR(64))");
            s.execute("INSERT INTO pets VALUES(1, 'rex')");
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

    @Test public void tablePickerSelectsOtherTableAndDismissKeepsCurrent()
            throws Exception {
        String initialLabel = pollTableButtonLabel(30_000);
        assertTrue("Initial table label is a fixture table: " + initialLabel,
                initialLabel.equals("PEOPLE") || initialLabel.equals("PETS"));
        String otherLabel = initialLabel.equals("PEOPLE") ? "PETS" : "PEOPLE";
        String otherCell = otherLabel.equals("PEOPLE") ? "ada" : "rex";

        clickTableButton();
        View dialog = pollDialog(context.getString(R.string.sqlite_choose_table), 30_000);
        assertNotNull("Table picker shown", dialog);
        ListView list = find(dialog, ListView.class);
        assertNotNull("Picker list present", list);
        List<String> labels = new ArrayList<>();
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < list.getAdapter().getCount(); i++) {
                labels.add(String.valueOf(list.getAdapter().getItem(i)));
            }
        });
        assertTrue("Both tables listed: " + labels,
                labels.contains("PEOPLE") && labels.contains("PETS"));
        int otherIndex = labels.indexOf(otherLabel);
        assertTrue("Other table index found", otherIndex >= 0);

        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(otherIndex, null, list), otherIndex,
                list.getAdapter().getItemId(otherIndex)));
        instrumentation.waitForIdleSync();
        assertTrue("Picker dismissed after selection",
                pollDialog(context.getString(R.string.sqlite_choose_table), 5_000) == null);
        assertEquals("Table button follows selection", otherLabel,
                pollTableButtonLabel(15_000));
        pollTextInDecor(otherCell, 15_000);

        // Reopen and dismiss without selecting: current table unchanged.
        clickTableButton();
        View dialog2 = pollDialog(context.getString(R.string.sqlite_choose_table), 30_000);
        assertNotNull("Table picker shown again", dialog2);
        tapOutsideDialog(dialog2);
        assertTrue("Picker dismissed on back",
                pollDialog(context.getString(R.string.sqlite_choose_table), 10_000) == null);
        assertEquals("Table unchanged after dismiss", otherLabel,
                pollTableButtonLabel(15_000));
    }

    private String pollTableButtonLabel(long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<String> current = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                View button = findTableButton(decor);
                if (button instanceof TextView textView) {
                    current.set(textView.getText().toString());
                }
            });
            seen = current.get();
            if ("PEOPLE".equals(seen) || "PETS".equals(seen)) return seen;
            Thread.sleep(250);
        }
        throw new AssertionError("Table button label not a fixture table: " + seen);
    }

    private void clickTableButton() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findTableButton(decor));
            });
            if (found.get() != null && found.get().isEnabled()) {
                instrumentation.runOnMainSync(() -> found.get().performClick());
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Table button never clickable");
    }

    private static View findTableButton(View view) {
        if (view instanceof android.widget.Button button
                && button.getText() != null
                && (button.getText().toString().equals("PEOPLE")
                        || button.getText().toString().equals("PETS")
                        || button.getText().toString().equals("people")
                        || button.getText().toString().equals("pets"))) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findTableButton(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void tapOutsideDialog(View dialogRoot) {
        // Cancelable dialogs dismiss on BACK; dispatch the key event
        // directly to the dialog decor (own-window dispatch is reliable,
        // unlike cross-app injection or global actions in this harness).
        instrumentation.runOnMainSync(() -> {
            long now = SystemClock.uptimeMillis();
            dialogRoot.dispatchKeyEvent(new android.view.KeyEvent(
                    now, now, android.view.KeyEvent.ACTION_DOWN,
                    android.view.KeyEvent.KEYCODE_BACK, 0));
            dialogRoot.dispatchKeyEvent(new android.view.KeyEvent(
                    now, now + 50, android.view.KeyEvent.ACTION_UP,
                    android.view.KeyEvent.KEYCODE_BACK, 0));
        });
        instrumentation.waitForIdleSync();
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
