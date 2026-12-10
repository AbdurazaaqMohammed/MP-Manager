package io.github.abdurazaaqmohammed.feature.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.database.realm.RealmEditor;
import io.realm.DynamicRealm;
import io.realm.DynamicRealmObject;
import io.realm.RealmConfiguration;
import io.realm.RealmFieldType;

/** Exercises the dynamic Realm layer against a real Realm file. */
public class RealmEditorTest {

    private Context context;
    private File root;

    @Before
    public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        DatabaseRuntimeLibs.ensureRealmLoaded(context);
        io.realm.Realm.init(context);
        root = new File(context.getCacheDir(), "realm_editor_test");
        deleteTree(root);
        assertTrue(root.mkdirs());
    }

    @After
    public void tearDown() {
        deleteTree(root);
    }

    private File createSample(String name, int schemaVersion) {
        File file = new File(root, name);
        deleteTree(file);
        RealmConfiguration config = new RealmConfiguration.Builder()
                .directory(root)
                .name(name)
                .schemaVersion(schemaVersion)
                .allowWritesOnUiThread(true)
                .build();
        DynamicRealm realm = DynamicRealm.getInstance(config);
        realm.executeTransaction(r -> {
            r.getSchema().create("Person")
                    .addField("id", Long.class)
                    .addField("name", String.class)
                    .addField("score", Double.class)
                    .addPrimaryKey("id");
            DynamicRealmObject ada = r.createObject("Person", 1L);
            ada.set("name", "ada");
            ada.set("score", 10.5);
            DynamicRealmObject grace = r.createObject("Person", 2L);
            grace.set("name", "grace");
            grace.set("score", 20.0);
        });
        realm.close();
        return file;
    }

    /** Opens a copy so the Realm config cache never sees two configs on one path. */
    private File workingCopy(File source) throws Exception {
        File dir = new File(root, "work");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        File copy = new File(dir, source.getName());
        deleteTree(copy);
        io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave.copyFile(source, copy);
        return copy;
    }

    @Test
    public void browsesEditsAndPersistsAcrossHigherSchemaVersion() throws Exception {
        File source = createSample("case1.realm", 7);
        File file = workingCopy(source);
        assertTrue(file.isFile());

        RealmEditor editor = new RealmEditor(file);
        editor.open();
        List<RealmEditor.ClassInfo> classes = editor.loadClasses();
        assertEquals(1, classes.size());
        assertEquals("Person", classes.get(0).name);
        assertEquals("id", classes.get(0).primaryKey);
        assertEquals(3, classes.get(0).fields.size());

        RealmEditor.Page page = editor.loadPage("Person", 0);
        assertEquals(2, page.totalRows);
        assertEquals("ada", page.rows.get(0)[1]);

        DynamicRealmObject ada = page.objects.get(0);
        Map<String, Object> update = new LinkedHashMap<>();
        update.put("name", "ada lovelace");
        editor.updateRow(ada, update);

        Map<String, Object> insert = new LinkedHashMap<>();
        insert.put("id", 3L);
        insert.put("name", "linus");
        insert.put("score", 30.0);
        editor.insertRow("Person", insert);
        assertEquals(3, editor.loadPage("Person", 0).totalRows);

        RealmEditor.Page all = editor.loadPage("Person", 0);
        for (int i = 0; i < all.objects.size(); i++) {
            if ("linus".equals(all.rows.get(i)[1])) {
                editor.deleteRow(all.objects.get(i));
                break;
            }
        }
        assertEquals(2, editor.loadPage("Person", 0).totalRows);

        editor.createClass("Note");
        editor.addField("Note", "body", RealmFieldType.STRING, false, false);
        editor.close();

        RealmEditor reopened = new RealmEditor(file);
        reopened.open();
        assertEquals(2, reopened.loadClasses().size());
        RealmEditor.Page persisted = reopened.loadPage("Person", 0);
        assertEquals(2, persisted.totalRows);
        assertEquals("ada lovelace", persisted.rows.get(0)[1]);
        reopened.close();
    }

    @Test
    public void removesFieldAndClearsRows() throws Exception {
        File source = createSample("case2.realm", 0);
        File file = workingCopy(source);
        RealmEditor editor = new RealmEditor(file);
        editor.open();
        editor.clearClass("Person");
        assertEquals(0, editor.loadPage("Person", 0).totalRows);

        editor.addField("Person", "active", RealmFieldType.BOOLEAN, false, false);
        RealmEditor.ClassInfo info = editor.loadClasses().get(0);
        assertNotNull(info.field("active"));
        editor.removeField("Person", "active");
        assertNotNull(editor.loadClasses().get(0));
        assertFalse(editor.loadClasses().get(0).field("active") != null);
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

