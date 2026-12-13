package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class FileToolsActionsTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void swapExchangesBothNamesAndContents() throws Exception {
        File first = write("alpha.txt", "first");
        File second = write("beta.txt", "second");
        FileToolsActions.swapFileNames(first, second);
        File alpha = new File(temp.getRoot(), "alpha.txt");
        File beta = new File(temp.getRoot(), "beta.txt");
        assertTrue(alpha.isFile());
        assertTrue(beta.isFile());
        assertEquals("second", Files.readString(alpha.toPath(), StandardCharsets.UTF_8));
        assertEquals("first", Files.readString(beta.toPath(), StandardCharsets.UTF_8));
    }

    @Test
    public void swapRefusesDifferentFolders() throws Exception {
        File folder = temp.newFolder("other");
        File a = write("a.txt", "a");
        File b = new File(folder, "b.txt");
        Files.write(b.toPath(), "b".getBytes(StandardCharsets.UTF_8));
        try {
            FileToolsActions.swapFileNames(a, b);
            fail("Cross-folder swap must be rejected");
        } catch (Exception expected) {
            assertTrue(a.isFile());
            assertTrue(b.isFile());
        }
    }

    @Test
    public void exportWritesFoldersAndFiles() throws Exception {
        File child = temp.newFolder("child");
        File file = write("payload.txt", "hello");
        List<File> entries = Arrays.asList(child, file);
        File listing = FileToolsActions.exportFileList(temp.getRoot(), entries);
        assertTrue(listing.isFile());
        String body = Files.readString(listing.toPath(), StandardCharsets.UTF_8);
        assertTrue(body.contains("payload.txt"));
        assertTrue(body.contains("child"));
        assertTrue(body.startsWith("MP Manager file list"));
    }

    private File write(String name, String body) throws Exception {
        File file = new File(temp.getRoot(), name);
        Files.write(file.toPath(), body.getBytes(StandardCharsets.UTF_8));
        return file;
    }
}
