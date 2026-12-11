package io.github.abdurazaaqmohammed.feature.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSqlUtils;

/** BLOB editing, CSV export and transactional CSV import on a real SQLite file. */
public class SqliteToolsEditorTest {

    private Context context;
    private File root;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = new File(context.getCacheDir(), "sqlite_tools_test");
        deleteTree(root);
        assertTrue(root.mkdirs());
    }

    @After
    public void tearDown() {
        deleteTree(root);
    }

    private File createDatabase() {
        File file = new File(root, "people.db");
        deleteTree(file);
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        db.execSQL("CREATE TABLE people (id INTEGER PRIMARY KEY, name TEXT NOT NULL, photo BLOB)");
        db.execSQL("INSERT INTO people (id, name, photo) VALUES (1, 'ada', x'00ff10')");
        db.execSQL("INSERT INTO people (id, name, photo) VALUES (2, 'grace', NULL)");
        db.close();
        return file;
    }

    @Test
    public void readsExportsImportsAndPersistsBlobRows() throws Exception {
        File file = createDatabase();
        assertEquals(DatabaseFormat.Kind.SQLITE, DatabaseFormat.detect(file).kind);

        SqliteEditor editor = new SqliteEditor(file);
        editor.open();
        SqliteEditor.TableInfo table = editor.loadTable("people");
        assertTrue(table.editable);
        assertEquals(2, editor.loadPage(table, "", null, true, 0).totalRows);
        assertTrue(editor.integrityProblems().isEmpty());

        SqliteEditor.Page page = editor.loadPage(table, "", null, true, 0);
        byte[] original = editor.readBlob(table, page.keys.get(0), "photo");
        assertNotNull(original);
        assertEquals(3, original.length);
        assertEquals(0x00, original[0] & 0xff);
        assertEquals(0xff, original[1] & 0xff);

        StringWriter writer = new StringWriter();
        assertEquals(2, editor.exportCsv(table, writer));
        String csv = writer.toString();
        assertTrue(csv.startsWith("id,name,photo"));
        assertTrue(csv.contains("00ff10"));

        byte[] replacement = {(byte) 0xde, (byte) 0xad, (byte) 0xbe, (byte) 0xef};
        editor.updateCell(table, page.keys.get(0), "photo", replacement);
        assertEquals(4, editor.readBlob(table, page.keys.get(0), "photo").length);

        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, Object> first = new LinkedHashMap<>();
        first.put("id", 3L);
        first.put("name", "linus");
        first.put("photo", SqliteSqlUtils.parseHex("0102"));
        rows.add(first);
        Map<String, Object> second = new LinkedHashMap<>();
        second.put("id", 4L);
        second.put("name", "margaret");
        second.put("photo", null);
        rows.add(second);
        assertEquals(2, editor.importRows(table, rows));
        assertEquals(4, editor.loadPage(table, "", null, true, 0).totalRows);
        editor.close();

        SqliteEditor reopened = new SqliteEditor(file);
        reopened.open();
        SqliteEditor.TableInfo again = reopened.loadTable("people");
        SqliteEditor.Page all = reopened.loadPage(again, "", null, true, 0);
        assertEquals(4, all.totalRows);
        byte[] stored = reopened.readBlob(again, all.keys.get(0), "photo");
        assertEquals(4, stored.length);
        assertEquals((byte) 0xde, stored[0]);
        reopened.close();
    }

    @Test
    public void importBatchRollsBackOnBadRow() throws Exception {
        File file = createDatabase();
        SqliteEditor editor = new SqliteEditor(file);
        editor.open();
        SqliteEditor.TableInfo table = editor.loadTable("people");

        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, Object> good = new LinkedHashMap<>();
        good.put("id", 9L);
        good.put("name", "temporary");
        rows.add(good);
        Map<String, Object> duplicate = new LinkedHashMap<>();
        duplicate.put("id", 1L);
        duplicate.put("name", "conflict");
        rows.add(duplicate);

        boolean failed = false;
        try {
            editor.importRows(table, rows);
        } catch (Exception e) {
            failed = true;
        }
        assertTrue(failed);
        assertEquals(2, editor.loadPage(table, "", null, true, 0).totalRows);
        editor.close();
    }

    @Test
    public void infoReportsBothSchemaAndUserVersion() throws Exception {
        File file = createDatabase();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        db.execSQL("PRAGMA user_version = 5");
        db.close();

        SqliteEditor editor = new SqliteEditor(file);
        editor.open();
        Map<String, String> info = editor.databaseInfo();
        editor.close();

        assertEquals("5", info.get("User version"));
        String schemaVersion = info.get("Schema version");
        assertNotNull(schemaVersion);
        assertTrue(schemaVersion, Integer.parseInt(schemaVersion) > 0);
        assertTrue(!schemaVersion.equals(info.get("User version")));
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
