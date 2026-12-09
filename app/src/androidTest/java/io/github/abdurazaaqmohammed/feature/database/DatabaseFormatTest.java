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
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Content-first format routing, including the formats with no editor yet. */
public class DatabaseFormatTest {

    private Context context;
    private File root;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = new File(context.getCacheDir(), "db_format_test");
        deleteTree(root);
        assertTrue(root.mkdirs());
    }

    @After
    public void tearDown() {
        deleteTree(root);
    }

    @Test
    public void detectsPlainSqliteByContentEvenWithoutExtension() throws Exception {
        File file = new File(root, "settings");
        write(file, "SQLite format 3\u0000rest of a database".getBytes(StandardCharsets.ISO_8859_1));
        DatabaseFormat format = DatabaseFormat.detect(file);
        assertEquals(DatabaseFormat.Kind.SQLITE, format.kind);
        assertTrue(format.editable());
    }

    @Test
    public void detectsSqlCipherCandidateByExtensionAndMissingHeader() throws Exception {
        File file = new File(root, "secret.db");
        byte[] filler = new byte[1024];
        for (int i = 0; i < filler.length; i++) filler[i] = (byte) (i * 31);
        write(file, filler);
        DatabaseFormat format = DatabaseFormat.detect(file);
        assertEquals(DatabaseFormat.Kind.SQLCIPHER, format.kind);
        assertTrue(format.editable());
    }

    @Test
    public void detectsH2AndRealmNames() throws Exception {
        File h2 = new File(root, "people.mv.db");
        write(h2, "H:2".getBytes(StandardCharsets.ISO_8859_1));
        assertEquals(DatabaseFormat.Kind.H2, DatabaseFormat.detect(h2).kind);

        File realm = new File(root, "notes.realm");
        write(realm, new byte[]{(byte) 'T', (byte) 'D', (byte) 'R', (byte) 'F'});
        assertEquals(DatabaseFormat.Kind.REALM, DatabaseFormat.detect(realm).kind);
    }

    @Test
    public void detectsLevelDbAndRocksDbDirectories() throws Exception {
        File level = new File(root, "level");
        assertTrue(level.mkdirs());
        write(new File(level, "CURRENT"), "MANIFEST-000001\n".getBytes(StandardCharsets.UTF_8));
        write(new File(level, "MANIFEST-000001"), new byte[]{1, 2, 3});
        assertEquals(DatabaseFormat.Kind.LEVELDB, DatabaseFormat.detect(level).kind);

        File rocks = new File(root, "rocks");
        assertTrue(rocks.mkdirs());
        write(new File(rocks, "CURRENT"), "MANIFEST-000002\n".getBytes(StandardCharsets.UTF_8));
        write(new File(rocks, "MANIFEST-000002"),
                "rocksdb.table".getBytes(StandardCharsets.UTF_8));
        assertEquals(DatabaseFormat.Kind.ROCKSDB, DatabaseFormat.detect(rocks).kind);
    }

    @Test
    public void marksUnknownAndSidecarsReadOnly() throws Exception {
        File unknown = new File(root, "blob.bin");
        write(unknown, new byte[]{9, 8, 7});
        DatabaseFormat format = DatabaseFormat.detect(unknown);
        assertEquals(DatabaseFormat.Kind.UNKNOWN, format.kind);
        assertFalse(format.editable());

        File wal = new File(root, "people.db-wal");
        write(wal, new byte[]{1});
        assertEquals(DatabaseFormat.Kind.SQLITE_WAL, DatabaseFormat.detect(wal).kind);
    }

    private static void write(File file, byte[] bytes) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
