package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import io.github.abdu.util.io.FileUtils;

public class FileUtilsElfMagicTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private static final byte[] ELF_MAGIC = {0x7F, 'E', 'L', 'F'};
    private static final byte[] NOT_MAGIC = {'n', 'o', 't', '!'};

    private File write(String name, byte[] content) throws IOException {
        File file = folder.newFile(name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content);
        }
        return file;
    }

    @Test
    public void hasElfMagic_realMagic_extensionlessFile_returnsTrue() throws IOException {
        assertTrue(FileUtils.hasElfMagic(write("binary", ELF_MAGIC)));
    }

    @Test
    public void hasElfMagic_validMagic_soFile_returnsTrue() throws IOException {
        assertTrue(FileUtils.hasElfMagic(write("libfoo.so", ELF_MAGIC)));
    }

    @Test
    public void hasElfMagic_nonMagic_soFile_returnsFalse() throws IOException {
        assertFalse(FileUtils.hasElfMagic(write("libfoo.so", NOT_MAGIC)));
    }

    @Test
    public void hasElfMagic_threeByteFile_returnsFalse() throws IOException {
        assertFalse(FileUtils.hasElfMagic(write("short", new byte[]{0x7F, 'E', 'L'})));
    }

    @Test
    public void hasElfMagic_null_returnsFalse() {
        assertFalse(FileUtils.hasElfMagic(null));
    }

    @Test
    public void hasElfMagic_missingFile_returnsFalse() {
        assertFalse(FileUtils.hasElfMagic(new File(folder.getRoot(), "missing.elf")));
    }

    @Test
    public void hasElfMagic_directory_returnsFalse() throws IOException {
        assertFalse(FileUtils.hasElfMagic(folder.newFolder("dir")));
    }

    @Test
    public void isElfFile_nonMagic_soFile_keepsExtensionFallback_returnsTrue() throws IOException {
        assertTrue(FileUtils.isElfFile(write("libfoo.so", NOT_MAGIC)));
    }

    @Test
    public void isElfFile_short_soFile_returnsFalse() throws IOException {
        assertFalse(FileUtils.isElfFile(write("libfoo.so", new byte[]{0x7F, 'E', 'L'})));
    }
}