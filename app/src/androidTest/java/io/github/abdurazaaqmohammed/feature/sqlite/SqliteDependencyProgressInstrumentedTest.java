package io.github.abdurazaaqmohammed.feature.sqlite;

import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Dependency-progress dialog (§8.158, #162 cipher cluster remainder):
 * retained-instance semantics on shared construction — first status creates
 * and shows the dialog, later statuses reuse the same instance updating
 * label/bar, hide dismisses and clears the fields, and a later status
 * creates a fresh instance. Driven reflectively on a launched viewer
 * (the dialog normally appears only during SQLCipher provisioning).
 */
@SdkSuppress(minSdkVersion = 29)
public class SqliteDependencyProgressInstrumentedTest {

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
        fixtureDir = new File(context.getCacheDir(), "sqlite-dependency-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "people.db");
        if (fixture.exists()) fixture.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(fixture, null);
        db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT)");
        db.execSQL("INSERT INTO people (id, name) VALUES (1, 'ada')");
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

    @Test public void dependencyProgressDialogLifecycleReusesInstance()
            throws Exception {
        invokeShow("Downloading SQLCipher", 0, 0);
        AlertDialog first = dependencyDialog();
        assertNotNull("Dependency dialog created", first);
        assertTrue("Dependency dialog showing", first.isShowing());
        assertNotNull("Cipher title window shown",
                pollDialog(context.getString(R.string.sqlite_cipher_title), 15_000));
        TextView label = dependencyLabel();
        assertNotNull("Status label present", label);
        assertEquals("Status label text", "Downloading SQLCipher",
                label.getText().toString());
        assertTrue("Bar indeterminate without total",
                dependencyBar().isIndeterminate());

        // Second status reuses the retained instance and updates determinate state.
        invokeShow("Downloading SQLCipher", 50, 100);
        assertSame("Dialog instance retained across statuses", first, dependencyDialog());
        ProgressBar bar = dependencyBar();
        assertFalse("Bar determinate with total", bar.isIndeterminate());
        assertEquals("Bar max", 100, bar.getMax());
        assertEquals("Bar progress", 50, bar.getProgress());

        // Hide clears the retained fields and dismisses the window.
        invokeHide();
        assertNull("Dialog field cleared on hide", dependencyDialog());
        assertNull("Label field cleared on hide", dependencyLabel());
        assertTrue("Cipher window gone after hide",
                pollDialog(context.getString(R.string.sqlite_cipher_title), 5_000) == null);

        // A later status creates a fresh instance.
        invokeShow("Retrying download", 0, 0);
        AlertDialog second = dependencyDialog();
        assertNotNull("Dependency dialog recreated", second);
        assertTrue("Recreated dialog showing", second.isShowing());
        assertTrue("Recreated instance differs", second != first);
        assertEquals("Recreated status label", "Retrying download",
                dependencyLabel().getText().toString());
        invokeHide();
        assertNull("Dialog cleared after final hide", dependencyDialog());
    }

    private void invokeShow(String status, long bytes, long total) throws Exception {
        Method show = SqliteViewerActivity.class.getDeclaredMethod(
                "showDependencyProgress", String.class, long.class, long.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host, status, bytes, total);
            } catch (Exception e) {
                throw new AssertionError("showDependencyProgress failed", e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void invokeHide() throws Exception {
        Method hide = SqliteViewerActivity.class.getDeclaredMethod("hideDependencyProgress");
        hide.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                hide.invoke(host);
            } catch (Exception e) {
                throw new AssertionError("hideDependencyProgress failed", e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private AlertDialog dependencyDialog() throws Exception {
        AtomicReference<AlertDialog> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = SqliteViewerActivity.class.getDeclaredField("dependencyDialog");
                field.setAccessible(true);
                value.set((AlertDialog) field.get(host));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    private TextView dependencyLabel() throws Exception {
        AtomicReference<TextView> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = SqliteViewerActivity.class.getDeclaredField("dependencyLabel");
                field.setAccessible(true);
                value.set((TextView) field.get(host));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    private ProgressBar dependencyBar() throws Exception {
        AtomicReference<ProgressBar> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = SqliteViewerActivity.class.getDeclaredField("dependencyBar");
                field.setAccessible(true);
                value.set((ProgressBar) field.get(host));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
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

    private static android.app.Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof android.app.Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof android.app.Activity activity ? activity : null;
    }
}
