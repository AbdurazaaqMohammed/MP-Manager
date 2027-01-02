package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import io.github.abdu.util.io.FileUtils;

public class FileUtilsSameFileTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void sameFileReturnsTrueForIdenticalPath() throws Exception {
        File file = folder.newFile("a.txt");
        assertTrue(FileUtils.sameFile(file, new File(file.getPath())));
        assertTrue(FileUtils.sameFile(file, file));
    }

    @Test
    public void sameFileReturnsTrueForDotDotSegment() throws Exception {
        File file = folder.newFile("a.txt");
        File subdir = folder.newFolder("subdir");
        File alias = new File(subdir, ".." + File.separator + "a.txt");
        assertTrue(FileUtils.sameFile(file, alias));
    }

    @Test
    public void sameFileReturnsFalseForDifferentFiles() throws Exception {
        File file = folder.newFile("a.txt");
        File other = folder.newFile("b.txt");
        assertFalse(FileUtils.sameFile(file, other));
    }

    @Test
    public void sameFileReturnsFalseForNullArguments() throws Exception {
        File file = folder.newFile("a.txt");
        assertFalse(FileUtils.sameFile(null, file));
        assertFalse(FileUtils.sameFile(file, null));
        assertFalse(FileUtils.sameFile(null, null));
    }
}
