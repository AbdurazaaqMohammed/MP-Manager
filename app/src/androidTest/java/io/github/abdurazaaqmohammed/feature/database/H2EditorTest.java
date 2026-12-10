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
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.database.h2.H2Editor;

/** Exercises the H2 editor layer against a real H2 file. */
public class H2EditorTest {
    private Context context;
    private File root;

    @Before
    public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = new File(context.getCacheDir(), "h2_editor_test");
        deleteTree(root);
        assertTrue(root.mkdirs());
        DatabaseRuntimeLibs.ensureH2Driver(context);
        File base = new File(root, "people");
        try (Connection c = DriverManager.getConnection(
                "jdbc:h2:file:" + base.getAbsolutePath(), "sa", "");
             Statement s = c.createStatement()) {
            s.execute("CREATE TABLE people(id INT PRIMARY KEY, name VARCHAR(64), score INT)");
            s.execute("INSERT INTO people VALUES(1, 'ada', 10)");
            s.execute("INSERT INTO people VALUES(2, 'grace', 20)");
            s.execute("CREATE TABLE notes(body VARCHAR(64))");
        }
    }

    @After
    public void tearDown() {
        deleteTree(root);
    }

    @Test
    public void browsesEditsAndPersists() throws Exception {
        File file = new File(root, "people.mv.db");
        assertTrue(file.isFile());
        H2Editor editor = new H2Editor(context, file);
        editor.open();
        assertFalse(editor.isReadOnly());
        assertEquals(2, editor.loadTables().size());

        H2Editor.Table people = editor.loadTable("PUBLIC", "people");
        assertTrue(people.editable);
        assertEquals(1, people.primaryKey.size());
        H2Editor.Page page = editor.loadPage(people, "", null, true, 0);
        assertEquals(2, page.totalRows);
        assertEquals("ada", page.rows.get(0)[1]);

        Map<String, Object> update = new LinkedHashMap<>();
        update.put("name", "ada lovelace");
        editor.updateRow(people, page.keys.get(0), update);
        assertEquals("ada lovelace",
                editor.loadPage(people, "lovelace", null, true, 0).rows.get(0)[1]);

        Map<String, Object> insert = new LinkedHashMap<>();
        insert.put("id", 3);
        insert.put("name", "linus");
        editor.insertRow(people, insert);
        assertEquals(3, editor.loadPage(people, "", null, true, 0).totalRows);

        H2Editor.Table withKey = editor.loadTable("PUBLIC", "people");
        H2Editor.Page all = editor.loadPage(withKey, "linus", null, true, 0);
        editor.deleteRow(withKey, all.keys.get(0));
        assertEquals(2, editor.loadPage(withKey, "", null, true, 0).totalRows);

        editor.quickCheck();
        editor.close();

        H2Editor reopened = new H2Editor(context, file);
        reopened.open();
        H2Editor.Page persisted = reopened.loadPage(
                reopened.loadTable("PUBLIC", "people"), "", null, true, 0);
        assertEquals(2, persisted.totalRows);
        assertEquals("ada lovelace", persisted.rows.get(0)[1]);
        reopened.close();
    }

    @Test
    public void sqlResultsAndReadOnlyTables() throws Exception {
        H2Editor editor = new H2Editor(context, new File(root, "people.mv.db"));
        editor.open();
        H2Editor.SqlResult result = editor.executeSql(
                "SELECT name FROM people ORDER BY id; UPDATE people SET score = 99 WHERE id = 2");
        assertEquals(1, result.affectedRows);
        assertTrue(result.changed);
        H2Editor.Table notes = editor.loadTable("PUBLIC", "notes");
        assertFalse(notes.editable);
        editor.close();
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
