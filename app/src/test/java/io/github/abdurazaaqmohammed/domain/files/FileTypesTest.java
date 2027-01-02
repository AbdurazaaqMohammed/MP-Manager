package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import io.github.abdu.domain.files.FileTypes;

/**
 * Unit checks for {@link FileTypes#isPlainLocal(File)}.
 */
public class FileTypesTest {

    @Test
    public void plainTempFileIsPlainLocal() throws IOException {
        File file = File.createTempFile("filetypes", "test");
        try {
            assertTrue(FileTypes.isPlainLocal(file));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Test
    public void nullIsNotPlainLocal() {
        assertFalse(FileTypes.isPlainLocal(null));
    }

    @Test
    public void safPathFileIsNotPlainLocal() {
        assertFalse(FileTypes.isPlainLocal(new File("saf:com.example/-/doc")));
    }
}
