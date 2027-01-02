package io.github.abdu.feature.sqlite;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import io.github.abdu.feature.sqlite.SqlCipherLibraries;

/** Digest and ELF checks used by the SQLCipher provisioning path. */
public class SqlCipherLibrariesTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void sha256MatchesKnownVector() throws Exception {
        File file = folder.newFile("vector.bin");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write("abc".getBytes(StandardCharsets.US_ASCII));
        }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                SqlCipherLibraries.sha256(file));
    }

    @Test
    public void elfMagicIsRecognised() throws Exception {
        File elf = folder.newFile("lib.so");
        try (FileOutputStream out = new FileOutputStream(elf)) {
            out.write(new byte[] {0x7F, 'E', 'L', 'F', 2, 1, 1, 0});
        }
        assertTrue(SqlCipherLibraries.looksLikeElf(elf));
    }

    @Test
    public void nonElfAndEmptyFilesAreRejected() throws Exception {
        File text = folder.newFile("notes.txt");
        try (FileOutputStream out = new FileOutputStream(text)) {
            out.write("not a shared object".getBytes(StandardCharsets.US_ASCII));
        }
        assertFalse(SqlCipherLibraries.looksLikeElf(text));

        File empty = folder.newFile("empty.bin");
        assertFalse(SqlCipherLibraries.looksLikeElf(empty));
        assertFalse(SqlCipherLibraries.looksLikeElf(new File(folder.getRoot(), "missing.bin")));
    }

    @Test
    public void digestOfMissingFileThrows() {
        try {
            SqlCipherLibraries.sha256(new File(folder.getRoot(), "missing.bin"));
            throw new AssertionError("expected an IOException");
        } catch (java.io.IOException expected) {
            // expected
        }
    }
}
