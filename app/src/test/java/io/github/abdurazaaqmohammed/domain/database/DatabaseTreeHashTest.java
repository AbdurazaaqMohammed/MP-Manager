package io.github.abdurazaaqmohammed.domain.database;

import static org.junit.Assert.assertEquals;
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

import io.github.abdu.feature.database.DatabaseFiles;
import io.github.abdu.util.hash.Sha256;
import io.github.abdu.domain.database.DatabaseTree;
import io.github.abdu.domain.database.DatabaseTreeHash;

/**
 * Hash regressions for the transactional database folder save. Cases 7-9 of
 * cards/26.md. Case 8 calls the origin saveDirectory, which stays in
 * feature/database (26.md row 8).
 */
public class DatabaseTreeHashTest {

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

    /** Case 7: sha256TreeRejectsSymlinkCycle. */
    @Test
    public void sha256TreeRejectsSymlinkCycle() throws Exception {
        File root = folder.getRoot();
        File source = new File(root, "cyclic");
        writeTree(source, tree("a.txt", "12345"));
        createSymlink(new File(source, "loop"), source);

        try {
            DatabaseTreeHash.sha256Tree(source);
            fail("expected symlink rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Symbolic links"));
        }
    }

    /** Case 8: sha256TreeMatchesSavedSaveResult. */
    @Test
    public void sha256TreeMatchesSavedSaveResult() throws Exception {
        File root = folder.getRoot();
        File target = new File(root, "dbdir");
        File working = new File(root, "dbdir-work");
        writeTree(target, tree(
                "a.txt", "original-a",
                "c.txt", "original-c",
                "sub/b.txt", "original-b"));
        writeTree(working, tree(
                "a.txt", "edited-a",
                "d.txt", "new-d",
                "sub/b.txt", "edited-b"));

        DatabaseFiles.SaveResult result =
                DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), false);

        assertEquals(DatabaseTreeHash.sha256Tree(working), result.sha256);
    }

    /** Case 9: sha256MatchesSqliteSaveForFileBytes. */
    @Test
    public void sha256MatchesSqliteSaveForFileBytes() throws Exception {
        File file = new File(folder.getRoot(), "bytes.txt");
        writeText(file, "12345");

        String actual = Sha256.sha256(file);

        assertEquals("5994471abb01112afcc18159f6cc74b4f511b99806da59b3caf5a9c173cacfc5",
                actual);
        assertTrue("expected 64 lowercase hex chars: " + actual,
                actual.matches("[0-9a-f]{64}"));
    }

    // ------------------------------------------------------------------ helpers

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

    private static void writeText(File file, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }
}