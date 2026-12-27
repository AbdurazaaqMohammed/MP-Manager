package io.github.abdurazaaqmohammed.feature.sqlite;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Covers the current ProgressManager-based dependency progress holder on
 * SqliteViewerActivity: ensureDependencyProgress retains one instance,
 * hideDependencyProgress clears and dismisses it, and a later ensure creates
 * a fresh instance. Replaces the legacy AlertDialog-reflection version that
 * referenced removed private fields/methods.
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
            try { invokeHideOnMain(); } catch (Exception ignored) {}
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

    @Test public void dependencyProgressReusesRetainedInstance() throws Exception {
        ProgressManager first = ensureOnMain();
        assertNotNull("ProgressManager created", first);
        assertSame("Retained field holds same instance", first, fieldOnMain());
        ProgressManager second = ensureOnMain();
        assertSame("Second ensure reuses retained instance", first, second);
        invokeHideOnMain();
        assertNull("Field cleared after hide", fieldOnMain());
    }

    @Test public void afterHideEnsureCreatesFreshInstance() throws Exception {
        ProgressManager first = ensureOnMain();
        invokeHideOnMain();
        ProgressManager second = ensureOnMain();
        assertNotNull("Fresh ProgressManager after hide", second);
        assertTrue("New instance differs from pre-hide one", first != second);
        assertSame("Field updated to new instance", second, fieldOnMain());
        invokeHideOnMain();
        assertNull("Field cleared again", fieldOnMain());
    }

    @Test public void repeatedHideIsSafeAndLeavesNull() throws Exception {
        ensureOnMain();
        invokeHideOnMain();
        invokeHideOnMain();
        assertNull("Repeated hide keeps field null", fieldOnMain());
    }

    private ProgressManager ensureOnMain() {
        AtomicReference<ProgressManager> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                Method m = SqliteViewerActivity.class.getDeclaredMethod(
                        "ensureDependencyProgress", TransferControl.class);
                m.setAccessible(true);
                value.set((ProgressManager) m.invoke(host, (TransferControl) null));
            } catch (Exception e) {
                throw new AssertionError("ensureDependencyProgress failed", e);
            }
        });
        instrumentation.waitForIdleSync();
        return value.get();
    }

    private ProgressManager fieldOnMain() {
        AtomicReference<ProgressManager> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                Field f = SqliteViewerActivity.class.getDeclaredField("dependencyProgressPm");
                f.setAccessible(true);
                value.set((ProgressManager) f.get(host));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    private void invokeHideOnMain() {
        instrumentation.runOnMainSync(() -> {
            try {
                Method m = SqliteViewerActivity.class.getDeclaredMethod("hideDependencyProgress");
                m.setAccessible(true);
                m.invoke(host);
            } catch (Exception e) {
                throw new AssertionError("hideDependencyProgress failed", e);
            }
        });
        instrumentation.waitForIdleSync();
    }
}
