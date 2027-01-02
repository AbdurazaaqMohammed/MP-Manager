package io.github.abdurazaaqmohammed.domain.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.TreeMap;
import io.github.abdu.domain.database.DatabaseTree;

/**
 * copyTree, deleteTree and sizeOf regressions for the transactional
 * database folder save. Cases 1-6 of cards/26.md; shapes mirror
 * feature/database/DatabaseFilesTest.java.
 */
public class DatabaseTreeTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Before
    public void setUp() {
        DatabaseTree.ops = DatabaseTree.REAL_OPS;
    }

    @After
    public void tearDown() {
        DatabaseTree.ops = DatabaseTree.REAL_OPS;
    }

    // ---------------------------------------------------------------- copyTree

    /** Case 1: copyTreeRejectsDirectorySymlinkAndPreservesOutside. */
    @Test
    public void copyTreeRejectsDirectorySymlinkAndPreservesOutside() throws Exception {
        File root = folder.getRoot();
        File outside = outsideWithSentinel(root);
        File source = new File(root, "src-link");
        writeTree(source, tree("real.txt", "real"));
        createSymlink(new File(source, "linked"), outside);

        File destination = new File(root, "dest-link");
        try {
            DatabaseTree.copyTree(source, destination);
            fail("expected symlink rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Symbolic links"));
        }
        assertSentinelIntact(outside);
        assertFalse(new File(destination, "linked").exists());
    }

    /** Case 2: copyTreeRejectsSymlinkedSourceRoot. */
    @Test
    public void copyTreeRejectsSymlinkedSourceRoot() throws Exception {
        File root = folder.getRoot();
        File real = new File(root, "real-src");
        writeTree(real, tree("a.txt", "a"));
        File link = new File(root, "src-root-link");
        createSymlink(link, real);

        try {
            DatabaseTree.copyTree(link, new File(root, "dest-root"));
            fail("expected symlink rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("not available"));
        }
    }

    /** Case 3: copyTreeMirrorsKeyValueEditorWorkingCopy. */
    @Test
    public void copyTreeMirrorsKeyValueEditorWorkingCopy() throws Exception {
        File root = folder.getRoot();
        File source = new File(root, "source");
        writeTree(source, tree("alpha.txt", "1", "nested/beta.txt", "2"));
        File working = new File(root, "working");

        DatabaseTree.copyTree(source, working);

        assertEquals(snapshot(source), snapshot(working));
    }

    // --------------------------------------------------------------- deleteTree

    /** Case 4: deleteTreeRemovesLinkOnlyAndPreservesOutside. */
    @Test
    public void deleteTreeRemovesLinkOnlyAndPreservesOutside() throws Exception {
        File root = folder.getRoot();
        File outside = outsideWithSentinel(root);
        File treeRoot = new File(root, "tree-with-link");
        writeTree(treeRoot, tree("real.txt", "real"));
        createSymlink(new File(treeRoot, "linked"), outside);

        DatabaseTree.deleteTree(treeRoot);

        assertFalse(treeRoot.exists());
        assertSentinelIntact(outside);
    }

    /** Case 5: deleteTreeOnSymlinkItselfPreservesTarget. */
    @Test
    public void deleteTreeOnSymlinkItselfPreservesTarget() throws Exception {
        File root = folder.getRoot();
        File outside = outsideWithSentinel(root);
        File link = new File(root, "lonely-link");
        createSymlink(link, outside);

        DatabaseTree.deleteTree(link);

        assertFalse(Files.exists(link.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS));
        assertSentinelIntact(outside);
    }

    // ------------------------------------------------------------------- sizeOf

    /** Case 6: sizeOfTerminatesOnSymlinkCycle. */
    @Test
    public void sizeOfTerminatesOnSymlinkCycle() throws Exception {
        File root = folder.getRoot();
        File source = new File(root, "cyclic");
        writeTree(source, tree("a.txt", "12345"));
        createSymlink(new File(source, "loop"), source);

        assertEquals(5L, DatabaseTree.sizeOf(source));
    }

    // ------------------------------------------------------------------ helpers

    private File outsideWithSentinel(File root) throws Exception {
        File outside = new File(root, "outside");
        writeTree(outside, tree("sentinel.txt", "do not delete"));
        return outside;
    }

    private static void assertSentinelIntact(File outside) throws Exception {
        File sentinel = new File(outside, "sentinel.txt");
        assertTrue("outside sentinel still present", sentinel.isFile());
        assertEquals("do not delete", readText(sentinel));
    }

    private static void createSymlink(File link, File target) throws Exception {
        try {
            Files.createSymbolicLink(link.toPath(), target.toPath());
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            Assume.assumeTrue("symbolic links unavailable here: " + e, false);
        }
    }

    private static Map<String, String> tree(String... alternating) {
        Map<String, String> map = new TreeMap<>();
        for (int i = 0; i < alternating.length; i += 2) {
            map.put(alternating[i], alternating[i + 1]);
        }
        return map;
    }

    private static void writeTree(File base, Map<String, String> files) throws Exception {
        for (Map.Entry<String, String> entry : files.entrySet()) {
            File file = new File(base, entry.getKey());
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            writeText(file, entry.getValue());
        }
    }

    private static Map<String, String> snapshot(File base) throws Exception {
        Map<String, String> map = new TreeMap<>();
        collect(base, base, map);
        return map;
    }

    private static void collect(File base, File dir, Map<String, String> out)
            throws Exception {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory() && !DatabaseTree.isSymbolicLink(child)) {
                collect(base, child, out);
            } else if (child.isFile()) {
                String relative = child.getAbsolutePath()
                        .substring(base.getAbsolutePath().length() + 1)
                        .replace(File.separatorChar, '/');
                out.put(relative, readText(child));
            }
        }
    }

    private static void writeText(File file, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String readText(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }
}