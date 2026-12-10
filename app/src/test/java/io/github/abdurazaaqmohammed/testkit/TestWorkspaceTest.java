package io.github.abdurazaaqmohammed.testkit;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class TestWorkspaceTest {

    @Test
    public void writesAndReadsNestedPaths() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            File text = workspace.writeText("a/b/c.txt", "hello");
            assertEquals("hello", new String(workspace.read("a/b/c.txt"), StandardCharsets.UTF_8));
            assertTrue(text.isFile());
            assertEquals(workspace.root().resolve("a/b/c.txt").toFile(), text);
        }
    }

    @Test
    public void overwriteTruncatesOldContent() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            workspace.writeText("file.txt", "longer content");
            workspace.writeText("file.txt", "short");
            assertEquals("short", new String(workspace.read("file.txt"), StandardCharsets.UTF_8));
        }
    }

    @Test
    public void rejectsAbsolutePathsAndTraversal() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            File absolute = new File("C:/outside.txt");
            assertThrows(IllegalArgumentException.class,
                    () -> workspace.file(absolute.getAbsolutePath()));
            assertThrows(IllegalArgumentException.class,
                    () -> workspace.file("../outside.txt"));
            assertThrows(IllegalArgumentException.class,
                    () -> workspace.write("a/../../outside.txt", new byte[0]));
        }
    }

    @Test
    public void closeDeletesTheWholeTree() throws Exception {
        TestWorkspace workspace = TestWorkspace.create();
        File file = workspace.write("nested/deep/file.bin", ByteFixtures.ramp(64, 3));
        assertTrue(file.isFile());
        workspace.close();
        assertFalse(workspace.root().toFile().exists());
        // Closing twice is safe.
        workspace.close();
    }
}
