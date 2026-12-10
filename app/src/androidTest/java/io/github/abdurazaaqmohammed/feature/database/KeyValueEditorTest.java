package io.github.abdurazaaqmohammed.feature.database;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.iq80.leveldb.Options;
import org.iq80.leveldb.impl.Iq80DBFactory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.database.kv.KeyValueEditor;

/** LevelDB and RocksDB directory editing, including verified save-back. */
public class KeyValueEditorTest {

    private Context context;
    private File root;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = new File(context.getCacheDir(), "kv_editor_test");
        deleteTree(root);
        assertTrue(root.mkdirs());
    }

    @After
    public void tearDown() {
        deleteTree(root);
    }

    private File createLevelDb() throws Exception {
        File dir = new File(root, "level");
        Options options = new Options().createIfMissing(true);
        org.iq80.leveldb.DB db = Iq80DBFactory.factory.open(dir, options);
        db.put(bytes("alpha"), bytes("one"));
        db.put(bytes("beta"), bytes("two"));
        db.put(bytes("gamma"), bytes("three"));
        db.close();
        return dir;
    }

    private File createRocksDb() throws Exception {
        File dir = new File(root, "rocks");
        DatabaseRuntimeLibs.ensureRocksDbLoaded(context);
        try (org.rocksdb.Options options = new org.rocksdb.Options().setCreateIfMissing(true)) {
            try (org.rocksdb.RocksDB db = org.rocksdb.RocksDB.open(options, dir.getAbsolutePath())) {
                db.put(bytes("red"), bytes("1"));
                db.put(bytes("green"), bytes("2"));
            }
        }
        return dir;
    }

    @Test
    public void levelDbEditsAndSavesThroughDirectorySwap() throws Exception {
        File source = createLevelDb();
        assertEquals(DatabaseFormat.Kind.LEVELDB, DatabaseFormat.detect(source).kind);
        File working = new File(root, "level-work");
        DatabaseFiles.copyTree(source, working);

        KeyValueEditor editor = new KeyValueEditor(context, working, KeyValueEditor.Engine.LEVELDB);
        editor.open();
        KeyValueEditor.Page page = editor.loadPage(0);
        assertEquals(3, page.totalRows);
        assertEquals("alpha", new String(page.entries.get(0).key, StandardCharsets.UTF_8));

        editor.put(bytes("delta"), bytes("four"));
        editor.delete(bytes("beta"));
        editor.rename(bytes("gamma"), bytes("omega"), null);
        assertNull(editor.get(bytes("beta")));
        assertNotNull(editor.get(bytes("omega")));
        assertEquals(3, editor.loadPage(1).totalRows);

        KeyValueEditor.Page prefix = editor.loadPage("o", 0);
        assertEquals(1, prefix.totalRows);
        assertEquals("omega", new String(prefix.entries.get(0).key, StandardCharsets.UTF_8));

        editor.checkpoint();
        editor.close();

        String target = new File(root, "saved-level").getAbsolutePath();
        DatabaseFiles.SaveResult saved = DatabaseFiles.saveDirectory(context, working, target, false);
        assertTrue(saved.bytes > 0);
        assertEquals(64, saved.sha256.length());

        KeyValueEditor reopened = new KeyValueEditor(context, new File(target),
                KeyValueEditor.Engine.LEVELDB);
        reopened.open();
        assertEquals(3, reopened.loadPage(0).totalRows);
        assertArrayEquals(bytes("four"), reopened.get(bytes("delta")));
        assertNull(reopened.get(bytes("beta")));
        reopened.close();
    }

    @Test
    public void rocksDbOpensAndWrites() throws Exception {
        File source = createRocksDb();
        assertEquals(DatabaseFormat.Kind.ROCKSDB, DatabaseFormat.detect(source).kind);
        File working = new File(root, "rocks-work");
        DatabaseFiles.copyTree(source, working);

        KeyValueEditor editor = new KeyValueEditor(context, working, KeyValueEditor.Engine.ROCKSDB);
        editor.open();
        KeyValueEditor.Page page = editor.loadPage(0);
        assertEquals(2, page.totalRows);

        editor.put(bytes("blue"), bytes("3"));
        assertEquals(3, editor.loadPage(0).totalRows);
        assertArrayEquals(bytes("3"), editor.get(bytes("blue")));
        editor.delete(bytes("red"));
        assertNull(editor.get(bytes("red")));
        editor.checkpoint();
        editor.close();

        KeyValueEditor reopened = new KeyValueEditor(context, working, KeyValueEditor.Engine.ROCKSDB);
        reopened.open();
        assertEquals(2, reopened.loadPage(0).totalRows);
        List<KeyValueEditor.Entry> entries = reopened.loadPage(0).entries;
        assertEquals("blue", new String(entries.get(0).key, StandardCharsets.UTF_8));
        reopened.close();
    }

    @Test
    public void previewsTextAndHex() {
        assertEquals("hello", KeyValueEditor.preview(bytes("hello")));
        assertTrue(KeyValueEditor.preview(new byte[]{0, 1, 2}).startsWith("000102"));
        assertArrayEquals(new byte[]{0x0a, 0x0b}, KeyValueEditor.parseHex("0a 0b"));
        assertNull(KeyValueEditor.parseHex("zz"));
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
