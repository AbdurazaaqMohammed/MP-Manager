package io.github.abdurazaaqmohammed.feature.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.rocksdb.Options;
import org.rocksdb.RocksDB;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import io.realm.DynamicRealm;
import io.realm.Realm;
import io.realm.RealmConfiguration;

/**
 * Temporary engine feasibility probe. Runs on the emulator and verifies that
 * each candidate embedded engine can create, reopen and edit a database that
 * lives in normal app storage.
 */
public class EngineProbeTest {
    private Context context;
    private File root;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = new File(context.getCacheDir(), "engine_probe");
        deleteTree(root);
        assertTrue(root.mkdirs());
    }

    @After
    public void tearDown() {
        deleteTree(root);
    }

    @Test
    public void h2CreatesReopensAndEdits() throws Exception {
        Class.forName("org.h2.Driver");
        File base = new File(root, "h2probe");
        String url = "jdbc:h2:file:" + base.getAbsolutePath() + ";IFEXISTS=FALSE";
        try (Connection c = DriverManager.getConnection(url, "sa", "");
             Statement s = c.createStatement()) {
            s.execute("CREATE TABLE people(id INT PRIMARY KEY, name VARCHAR(64))");
            s.execute("INSERT INTO people VALUES(1, 'ada')");
        }
        assertTrue(new File(root, "h2probe.mv.db").isFile());
        String reopen = "jdbc:h2:file:" + base.getAbsolutePath() + ";IFEXISTS=TRUE";
        try (Connection c = DriverManager.getConnection(reopen, "sa", "");
             Statement s = c.createStatement()) {
            s.execute("UPDATE people SET name='grace' WHERE id=1");
            try (ResultSet rs = s.executeQuery("SELECT name FROM people WHERE id=1")) {
                assertTrue(rs.next());
                assertEquals("grace", rs.getString(1));
            }
        }
        try (Connection c = DriverManager.getConnection(reopen, "sa", "");
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM people")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1));
        }
    }

    @Test
    public void levelDbCreatesReopensAndEdits() throws Exception {
        File dir = new File(root, "levelprobe");
        org.iq80.leveldb.Options options = new org.iq80.leveldb.Options().createIfMissing(true);
        try (org.iq80.leveldb.DB db = org.iq80.leveldb.impl.Iq80DBFactory.factory.open(dir, options)) {
            db.put(bytes("alpha"), bytes("one"));
        }
        try (org.iq80.leveldb.DB db = org.iq80.leveldb.impl.Iq80DBFactory.factory.open(dir, options)) {
            db.put(bytes("beta"), bytes("two"));
            assertEquals("one", new String(db.get(bytes("alpha")), "UTF-8"));
            assertEquals("two", new String(db.get(bytes("beta")), "UTF-8"));
        }
    }

    @Test
    public void rocksDbCreatesReopensAndEdits() throws Exception {
        DatabaseRuntimeLibs.ensureRocksDbLoaded(context);
        File dir = new File(root, "rocksprobe");
        try (Options options = new Options().setCreateIfMissing(true);
             RocksDB db = RocksDB.open(options, dir.getAbsolutePath())) {
            db.put(bytes("alpha"), bytes("one"));
        }
        try (Options options = new Options().setCreateIfMissing(true);
             RocksDB db = RocksDB.open(options, dir.getAbsolutePath())) {
            db.put(bytes("beta"), bytes("two"));
            assertEquals("one", new String(db.get(bytes("alpha")), "UTF-8"));
            assertEquals("two", new String(db.get(bytes("beta")), "UTF-8"));
        }
    }

    @Test
    public void realmCreatesReopensAndEdits() throws Exception {
        DatabaseRuntimeLibs.ensureRealmLoaded(context);
        Realm.init(context);
        RealmConfiguration config = new RealmConfiguration.Builder()
                .directory(root)
                .name("realmprobe")
                .allowWritesOnUiThread(true)
                .build();
        try (DynamicRealm realm = DynamicRealm.getInstance(config)) {
            realm.beginTransaction();
            realm.getSchema().create("Person").addField("name", String.class);
            realm.createObject("Person").setString("name", "ada");
            realm.commitTransaction();
        }
        assertTrue(new File(config.getRealmDirectory(), config.getRealmFileName()).isFile());
        try (DynamicRealm realm = DynamicRealm.getInstance(config)) {
            assertEquals(1, realm.where("Person").count());
            realm.beginTransaction();
            realm.where("Person").findFirst().setString("name", "grace");
            realm.commitTransaction();
        }
        try (DynamicRealm realm = DynamicRealm.getInstance(config)) {
            assertEquals("grace", realm.where("Person").findFirst().getString("name"));
        }
    }

    @Test
    public void sqlCipherCreatesReopensAndRejectsWrongKey() throws Exception {
        io.github.abdurazaaqmohammed.feature.sqlite.SqlCipherLibraries
                .ensureLoaded(context, null);
        File file = new File(root, "cipher.db");
        try (net.zetetic.database.sqlcipher.SQLiteDatabase db =
                     net.zetetic.database.sqlcipher.SQLiteDatabase.openOrCreateDatabase(
                             file, "correct horse", null, null)) {
            db.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY, name TEXT)");
            db.execSQL("INSERT INTO people VALUES(1, 'ada')");
        }
        try (net.zetetic.database.sqlcipher.SQLiteDatabase db =
                     net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                             file.getAbsolutePath(), "correct horse", null,
                             net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READWRITE,
                             null)) {
            db.execSQL("UPDATE people SET name='grace' WHERE id=1");
            android.database.Cursor c = db.rawQuery("SELECT name FROM people WHERE id=1", null);
            assertTrue(c.moveToFirst());
            assertEquals("grace", c.getString(0));
            c.close();
        }
        boolean failed = false;
        try (net.zetetic.database.sqlcipher.SQLiteDatabase db =
                     net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                             file.getAbsolutePath(), "wrong key", null,
                             net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READWRITE,
                             null)) {
            db.rawQuery("SELECT count(*) FROM sqlite_master", null).close();
        } catch (Exception expected) {
            failed = true;
        }
        assertTrue("wrong key must not open the database", failed);
    }

    @Test
    public void plainSqliteIsRejectedBySqlCipher() throws Exception {
        io.github.abdurazaaqmohammed.feature.sqlite.SqlCipherLibraries
                .ensureLoaded(context, null);
        File file = new File(root, "plain.db");
        try (android.database.sqlite.SQLiteDatabase db =
                     android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null)) {
            db.execSQL("CREATE TABLE t(id INTEGER PRIMARY KEY)");
        }
        boolean failed = false;
        try (net.zetetic.database.sqlcipher.SQLiteDatabase db =
                     net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                             file.getAbsolutePath(), "secret", null,
                             net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READWRITE,
                             null)) {
            db.rawQuery("SELECT count(*) FROM sqlite_master", null).close();
        } catch (Exception expected) {
            failed = true;
        }
        assertTrue("sqlcipher must reject a plaintext database", failed);
    }

    private static byte[] bytes(String value) throws Exception {
        return value.getBytes("UTF-8");
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
