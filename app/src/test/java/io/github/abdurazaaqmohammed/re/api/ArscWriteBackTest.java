package io.github.abdurazaaqmohammed.re.api;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import io.github.abdu.re.api.ArscWriteBack;

public class ArscWriteBackTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    public void stagedFileReplacesDifferentSourceWithoutLeftovers() throws Exception {
        File sourceDir = tmp.newFolder("source");
        File source = new File(sourceDir, "resources.arsc");
        Files.write(source.toPath(), bytes("old-content"));
        File staged = tmp.newFile("staged.arsc");
        Files.write(staged.toPath(), bytes("new-content-written-by-editor"));

        ArscWriteBack.writeBack(null, staged, source.getAbsolutePath());

        assertArrayEquals(bytes("new-content-written-by-editor"), Files.readAllBytes(source.toPath()));
        String[] leftovers = sourceDir.list();
        assertEquals(1, leftovers == null ? -1 : leftovers.length);
        assertEquals("resources.arsc", leftovers[0]);
    }

    @Test
    public void sameFileWriteBackLeavesContentIntact() throws Exception {
        // Regression: the opener may hand the editor the original file itself,
        // and copying it back over itself used to truncate it to zero bytes.
        File file = tmp.newFile("resources.arsc");
        byte[] sentinel = bytes("sentinel-content-must-survive");
        Files.write(file.toPath(), sentinel);

        ArscWriteBack.writeBack(null, file, file.getAbsolutePath());

        assertArrayEquals(sentinel, Files.readAllBytes(file.toPath()));
    }

    @Test
    public void sameFileThroughSymlinkedDirectoryLeavesContentIntact() throws Exception {
        File realDir = tmp.newFolder("real");
        File source = new File(realDir, "resources.arsc");
        byte[] sentinel = bytes("sentinel-through-symlink");
        Files.write(source.toPath(), sentinel);

        Path linkDir = tmp.getRoot().toPath().resolve("linkdir");
        try {
            Files.createSymbolicLink(linkDir, realDir.toPath());
        } catch (Exception | LinkageError e) {
            Assume.assumeTrue("directory symlinks not supported here: " + e, false);
            return;
        }
        File stagedViaLink = linkDir.resolve("resources.arsc").toFile();
        assertTrue(stagedViaLink.isFile());

        ArscWriteBack.writeBack(null, stagedViaLink, source.getAbsolutePath());

        assertArrayEquals(sentinel, Files.readAllBytes(source.toPath()));
    }

    @Test
    public void missingStagedFileThrowsAndLeavesSourceUnchanged() throws Exception {
        File source = tmp.newFile("resources.arsc");
        byte[] sentinel = bytes("original-content");
        Files.write(source.toPath(), sentinel);
        File missingStaged = new File(tmp.getRoot(), "does-not-exist.arsc");

        assertThrows(IOException.class,
                () -> ArscWriteBack.writeBack(null, missingStaged, source.getAbsolutePath()));

        assertArrayEquals(sentinel, Files.readAllBytes(source.toPath()));
    }

    @Test
    public void sourceInNonexistentDirectoryThrowsAndCreatesNothing() throws Exception {
        File staged = tmp.newFile("staged.arsc");
        Files.write(staged.toPath(), bytes("staged-content"));
        File missingDir = new File(tmp.getRoot(), "no-such-dir");
        File source = new File(missingDir, "resources.arsc");

        assertThrows(IOException.class,
                () -> ArscWriteBack.writeBack(null, staged, source.getAbsolutePath()));

        assertFalse(source.exists());
        assertFalse(missingDir.exists());
    }
}
