package io.github.abdurazaaqmohammed.feature.sqlite;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import io.github.abdu.util.hash.HashUtil;
import io.github.abdu.util.hash.Sha256;
import io.github.abdu.feature.sqlite.SqliteSave;

public class SqliteSaveTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void sha256MatchesKnownVector() throws Exception {
        File file = folder.newFile("empty.bin");
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                Sha256.sha256(file));
    }

    @Test
    public void copyFileCopiesAllBytes() throws Exception {
        File source = folder.newFile("source.db");
        write(source, "hello database");
        File destination = new File(folder.getRoot(), "destination.db");

        SqliteSave.copyFile(source, destination);

        assertEquals(source.length(), destination.length());
        assertArrayEquals(read(source), read(destination));
    }

    @Test
    public void atomicCopyReplacesExistingDestination() throws Exception {
        File source = folder.newFile("new.db");
        write(source, "new contents");
        File destination = folder.newFile("old.db");
        write(destination, "old contents that are longer than the replacement");

        SqliteSave.atomicCopy(source, destination);

        assertArrayEquals(read(source), read(destination));
        File[] leftovers = folder.getRoot().listFiles((dir, name) -> name.endsWith(".mpsave"));
        assertTrue(leftovers == null || leftovers.length == 0);
    }

    @Test
    public void sameFileComparesCanonicalPaths() throws Exception {
        File file = folder.newFile("db.sqlite");
        File alias = new File(folder.getRoot(), "." + File.separator + "db.sqlite");
        assertTrue(SqliteSave.isSameFile(file, alias));
        assertFalse(SqliteSave.isSameFile(file, folder.newFile("other.sqlite")));
    }

    @Test
    public void hexUsesLowerCase() {
        assertEquals("00ff10", HashUtil.toHex(new byte[]{0x00, (byte) 0xFF, 0x10}));
    }

    @Test
    public void deleteWorkingCopyRemovesEverySidecar() throws Exception {
        File db = folder.newFile("working.db");
        write(db, "db");
        File wal = folder.newFile("working.db-wal");
        write(wal, "wal");
        File shm = folder.newFile("working.db-shm");
        write(shm, "shm");
        File journal = folder.newFile("working.db-journal");
        write(journal, "journal");

        SqliteSave.deleteWorkingCopy(db);

        assertFalse(db.exists());
        assertFalse(wal.exists());
        assertFalse(shm.exists());
        assertFalse(journal.exists());
    }

    private static void write(File file, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static byte[] read(File file) throws Exception {
        byte[] buffer = new byte[(int) file.length()];
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            int offset = 0;
            while (offset < buffer.length) {
                int read = in.read(buffer, offset, buffer.length - offset);
                if (read < 0) break;
                offset += read;
            }
            return Arrays.copyOf(buffer, offset);
        }
    }
}
