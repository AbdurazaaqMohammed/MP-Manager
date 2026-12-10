package io.github.abdurazaaqmohammed.feature.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.sqlite.SqlCipherLibraries;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;

/**
 * End-to-end check for the runtime SQLCipher provisioning: first use downloads
 * and verifies the pinned library, later opens reuse the cached copy, and plain
 * databases never require it.
 */
public class SqlCipherProvisioningTest {

    private Context context;
    private File root;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = new File(context.getCacheDir(), "cipher_provisioning");
        deleteTree(root);
        assertTrue(root.mkdirs());
    }

    @After
    public void tearDown() {
        deleteTree(root);
    }

    @Test
    public void downloadsOnceAndReopensEncryptedDatabase() throws Exception {
        final List<String> statuses = new ArrayList<>();
        SqlCipherLibraries.ensureLoaded(context, new SqlCipherLibraries.Progress() {
            @Override public void onStatus(String status) { statuses.add(status); }

            @Override public void onProgress(long bytes, long total) { }
        });
        assertTrue(SqlCipherLibraries.isLoaded());
        File library = new File(SqlCipherLibraries.libraryPath(context));
        assertTrue(library.isFile());
        assertTrue(library.length() > 0);
        assertFalse(library.canWrite());

        File db = new File(root, "encrypted.db");
        try (net.zetetic.database.sqlcipher.SQLiteDatabase raw =
                     net.zetetic.database.sqlcipher.SQLiteDatabase.openOrCreateDatabase(
                             db, "correct horse battery", null, null)) {
            raw.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY, name TEXT)");
            raw.execSQL("INSERT INTO people VALUES(1, 'ada')");
        }

        SqliteEditor editor = new SqliteEditor(context, db, "correct horse battery", null);
        editor.open();
        assertTrue(editor.loadTables().size() == 1);
        assertEquals("people", editor.loadTables().get(0).name);
        assertEquals(1, editor.countRows("people"));
        editor.close();

        // Second open must reuse the cached library; no status callbacks fire
        // because ensureLoaded returns before any download.
        final List<String> secondStatuses = new ArrayList<>();
        SqlCipherLibraries.ensureLoaded(context, new SqlCipherLibraries.Progress() {
            @Override public void onStatus(String status) { secondStatuses.add(status); }

            @Override public void onProgress(long bytes, long total) { }
        });
        assertTrue(secondStatuses.isEmpty());

        SqliteEditor reopened = new SqliteEditor(context, db, "correct horse battery", null);
        reopened.open();
        assertEquals(1, reopened.countRows("people"));
        reopened.close();
    }

    @Test
    public void plainDatabaseUsesPlatformSqlite() throws Exception {
        File db = new File(root, "plain.db");
        try (android.database.sqlite.SQLiteDatabase raw =
                     android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(db, null)) {
            raw.execSQL("CREATE TABLE notes(body TEXT)");
            raw.execSQL("INSERT INTO notes VALUES('plain')");
        }
        SqliteEditor editor = new SqliteEditor(db);
        editor.open();
        boolean found = false;
        for (SqliteEditor.TableInfo info : editor.loadTables()) {
            if ("notes".equals(info.name)) found = true;
        }
        assertTrue(found);
        assertEquals(1, editor.countRows("notes"));
        editor.close();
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
