package io.github.abdurazaaqmohammed.feature.database;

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
import io.github.abdu.feature.database.DatabaseFiles;

/**
 * Transactional directory-save regressions: injected rename, copy and hash
 * failures must never lose the original tree, with user backups disabled.
 * Symlink tests prove tree walks cannot be redirected outside the folder.
 */
public class DatabaseFilesTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private File root;
    private File target;
    private File working;
    private Map<String, String> originalTree;
    private Map<String, String> editedTree;

    @Before
    public void setUp() throws Exception {
        DatabaseTree.ops = DatabaseTree.REAL_OPS;
        root = folder.getRoot();
        target = new File(root, "dbdir");
        working = new File(root, "dbdir-work");
        originalTree = tree(
                "a.txt", "original-a",
                "c.txt", "original-c",
                "sub/b.txt", "original-b");
        editedTree = tree(
                "a.txt", "edited-a",
                "d.txt", "new-d",
                "sub/b.txt", "edited-b");
        writeTree(target, originalTree);
        writeTree(working, editedTree);
    }

    @After
    public void tearDown() {
        DatabaseTree.ops = DatabaseTree.REAL_OPS;
    }

    // ------------------------------------------------------------ happy paths

    @Test
    public void saveDirectorySwapsEditedTreeIntoPlace() throws Exception {
        DatabaseFiles.SaveResult result =
                DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), false);

        assertTrue(result.backupCreated == false);
        assertEquals(DatabaseFiles.sha256Tree(working), result.sha256);
        assertTreeEquals(editedTree, target);
        assertNoSaveLeftovers();
    }

    @Test
    public void saveDirectoryWithBackupsKeepsRestorePoint() throws Exception {
        DatabaseFiles.SaveResult result =
                DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), true);

        assertTrue(result.backupCreated);
        File backup = new File(root, "dbdir.bak");
        assertTreeEquals(editedTree, target);
        assertTreeEquals(originalTree, backup);
        assertNoSaveLeftovers();
    }

    @Test
    public void saveDirectoryCreatesTargetWhenAbsent() throws Exception {
        File fresh = new File(root, "freshdir");
        DatabaseFiles.saveDirectory(null, working, fresh.getAbsolutePath(), false);

        assertTreeEquals(editedTree, fresh);
        assertFalse(new File(root, ".freshdir.mpold").exists());
        assertFalse(new File(root, ".freshdir.mpsave").exists());
    }

    @Test
    public void renameRefusedInPlaceSaveSucceedsFromSnapshot() throws Exception {
        FakeOps ops = new FakeOps(target);
        ops.refuseAllRenames = true;
        DatabaseTree.ops = ops;

        DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), false);

        assertTreeEquals(editedTree, target);
        assertNoSaveLeftovers();
    }

    // ------------------------------------------------------- failure injection

    /**
     * The original review regression: the swap lands, verification rejects
     * it, and the old code deleted .mpold anyway because the target existed.
     */
    @Test
    public void hashMismatchAfterLandingRestoresOriginalWithBackupsOff() throws Exception {
        FakeOps ops = new FakeOps(target);
        // Call 1 for the target is the pre-save original hash (real);
        // later calls report a bogus digest, so the landed tree fails
        // verification exactly as a corrupted write would.
        ops.bogusTargetHashFromCall = 2;
        DatabaseTree.ops = ops;

        try {
            DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), false);
            fail("expected verification failure");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Verification failed"));
        }
        assertTreeEquals(originalTree, target);
        assertNoSaveLeftovers();
    }

    /** Rename refused everywhere: the in-place replace fails half-way. */
    @Test
    public void inPlaceCopyFailureRestoresOriginalWithBackupsOff() throws Exception {
        FakeOps ops = new FakeOps(target);
        ops.refuseAllRenames = true;
        ops.failTargetCopiesFrom = 2; // first forward copy lands, the rest fail
        ops.failTargetCopiesUntil = 2; // ...but the rollback copy-back succeeds
        DatabaseTree.ops = ops;

        try {
            DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), false);
            fail("expected injected copy failure");
        } catch (IOException expected) {
            assertEquals("injected copy failure", expected.getMessage());
        }
        assertTreeEquals(originalTree, target);
        assertNoSaveLeftovers();
    }

    /**
     * Forward copy fails and the rollback copy-back fails too: the retained
     * previous tree must survive on disk and recovery must restore it.
     */
    @Test
    public void failedRollbackRetainsPreviousTreeForRecovery() throws Exception {
        FakeOps ops = new FakeOps(target);
        ops.refuseAllRenames = true;
        ops.failTargetCopiesFrom = 2; // every later copy into the target fails
        DatabaseTree.ops = ops;

        File previous = new File(root, ".dbdir.mpold");
        try {
            DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), false);
            fail("expected injected copy failure");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("kept at"));
        }
        assertTrue("previous tree retained", previous.isDirectory());
        assertTreeEquals(originalTree, previous);
        assertFalse("partial target removed", target.exists());
        assertFalse(new File(root, ".dbdir.mpsave").exists());

        DatabaseTree.ops = DatabaseTree.REAL_OPS;
        DatabaseFiles.recoverInterrupted(target);
        assertTreeEquals(originalTree, target);
        assertFalse(previous.exists());
    }

    /** Staging rename refused, fallback copy refuses at the first file. */
    @Test
    public void stagingRenameRefusedAndCopyFailureRollsBackByRename() throws Exception {
        FakeOps ops = new FakeOps(target);
        ops.refuseStagingRenameToTarget = true;
        ops.failTargetCopiesFrom = 1;
        ops.failTargetCopiesUntil = 1;
        DatabaseTree.ops = ops;

        try {
            DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), false);
            fail("expected injected copy failure");
        } catch (IOException expected) {
            assertEquals("injected copy failure", expected.getMessage());
        }
        assertTreeEquals(originalTree, target);
        assertNoSaveLeftovers();
    }

    /** Staging rename refused but the fallback copy works: save succeeds. */
    @Test
    public void stagingRenameRefusedFallsBackToCopy() throws Exception {
        FakeOps ops = new FakeOps(target);
        ops.refuseStagingRenameToTarget = true;
        DatabaseTree.ops = ops;

        DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), false);

        assertTreeEquals(editedTree, target);
        assertNoSaveLeftovers();
    }

    /** A failure while assembling the stage must not touch the target. */
    @Test
    public void stagingCopyFailureLeavesTargetUntouched() throws Exception {
        FakeOps ops = new FakeOps(target);
        ops.failStagingCopies = true;
        DatabaseTree.ops = ops;

        try {
            DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), false);
            fail("expected injected copy failure");
        } catch (IOException expected) {
            assertEquals("injected copy failure", expected.getMessage());
        }
        assertTreeEquals(originalTree, target);
        assertNoSaveLeftovers();
    }

    // ---------------------------------------------------------------- symlinks

    @Test
    public void copyTreeRejectsDirectorySymlinkAndPreservesOutside() throws Exception {
        File outside = outsideWithSentinel();
        File source = new File(root, "src-link");
        writeTree(source, tree("real.txt", "real"));
        createSymlink(new File(source, "linked"), outside);

        File destination = new File(root, "dest-link");
        try {
            DatabaseFiles.copyTree(source, destination);
            fail("expected symlink rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Symbolic links"));
        }
        assertSentinelIntact(outside);
        assertFalse(new File(destination, "linked").exists());
    }

    @Test
    public void copyTreeRejectsSymlinkedSourceRoot() throws Exception {
        File real = new File(root, "real-src");
        writeTree(real, tree("a.txt", "a"));
        File link = new File(root, "src-root-link");
        createSymlink(link, real);

        try {
            DatabaseFiles.copyTree(link, new File(root, "dest-root"));
            fail("expected symlink rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("not available"));
        }
    }

    @Test
    public void sha256TreeRejectsSymlinkCycleAndSizeOfTerminates() throws Exception {
        File source = new File(root, "cyclic");
        writeTree(source, tree("a.txt", "12345"));
        createSymlink(new File(source, "loop"), source);

        try {
            DatabaseFiles.sha256Tree(source);
            fail("expected symlink rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Symbolic links"));
        }
        // sizeOf must not descend the cycle or count outside content.
        assertEquals(5L, DatabaseFiles.sizeOf(source));
    }

    @Test
    public void deleteTreeRemovesLinkOnlyAndPreservesOutside() throws Exception {
        File outside = outsideWithSentinel();
        File treeRoot = new File(root, "tree-with-link");
        writeTree(treeRoot, tree("real.txt", "real"));
        createSymlink(new File(treeRoot, "linked"), outside);

        DatabaseFiles.deleteTree(treeRoot);

        assertFalse(treeRoot.exists());
        assertSentinelIntact(outside);
    }

    @Test
    public void deleteTreeOnSymlinkItselfPreservesTarget() throws Exception {
        File outside = outsideWithSentinel();
        File link = new File(root, "lonely-link");
        createSymlink(link, outside);

        DatabaseFiles.deleteTree(link);

        assertFalse(Files.exists(link.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS));
        assertSentinelIntact(outside);
    }

    @Test
    public void saveDirectoryRejectsSymlinkedWorkingTreeWithoutTouchingTarget()
            throws Exception {
        File outside = outsideWithSentinel();
        createSymlink(new File(working, "linked"), outside);

        try {
            DatabaseFiles.saveDirectory(null, working, target.getAbsolutePath(), false);
            fail("expected symlink rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Symbolic links"));
        }
        assertTreeEquals(originalTree, target);
        assertSentinelIntact(outside);
    }

    // -------------------------------------------------- recovery (bake case 17)

    @Test
    public void recoveryWithoutPreviousClearsStages() throws Exception {
        File staging = new File(root, ".dbdir.mpsave");
        File restore = new File(root, ".dbdir.mprestore");
        writeTree(staging, editedTree);
        writeTree(restore, editedTree);

        DatabaseTree.recoverInterrupted(target);

        assertFalse(staging.exists());
        assertFalse(restore.exists());
        assertTreeEquals(originalTree, target);
    }

    // --------------------------------------------- isSymbolicLink (bake case 18)

    @Test
    public void nullFalseAndRealLinkTrue() throws Exception {
        File outside = outsideWithSentinel();
        File link = new File(root, "is-link");
        createSymlink(link, outside);

        assertFalse(DatabaseTree.isSymbolicLink(null));
        assertTrue(DatabaseTree.isSymbolicLink(link));
    }

    // ------------------------------------------------------------------ helpers

    private File outsideWithSentinel() throws Exception {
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

    private void assertNoSaveLeftovers() {
        assertFalse(new File(root, ".dbdir.mpsave").exists()
                || DatabaseFiles.isSymbolicLink(new File(root, ".dbdir.mpsave")));
        assertFalse(new File(root, ".dbdir.mpold").exists()
                || DatabaseFiles.isSymbolicLink(new File(root, ".dbdir.mpold")));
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
            if (child.isDirectory() && !DatabaseFiles.isSymbolicLink(child)) {
                collect(base, child, out);
            } else if (child.isFile()) {
                String relative = child.getAbsolutePath()
                        .substring(base.getAbsolutePath().length() + 1)
                        .replace(File.separatorChar, '/');
                out.put(relative, readText(child));
            }
        }
    }

    private static void assertTreeEquals(Map<String, String> expected, File actual)
            throws Exception {
        assertTrue("expected a directory: " + actual, actual.isDirectory());
        assertEquals(expected, snapshot(actual));
    }

    private static void writeText(File file, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String readText(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    /**
     * Failure-injecting TreeOps. Copies into the target directory are counted
     * so a test can fail the forward write but let the rollback copy-back
     * succeed (or fail both, to exercise retained-previous recovery).
     */
    private static final class FakeOps implements DatabaseTree.TreeOps {
        private final File targetDir;
        boolean refuseAllRenames;
        boolean refuseStagingRenameToTarget;
        boolean failStagingCopies;
        int failTargetCopiesFrom = Integer.MAX_VALUE;
        int failTargetCopiesUntil = Integer.MAX_VALUE;
        int bogusTargetHashFromCall = Integer.MAX_VALUE;

        private int targetCopyCount;
        private int targetHashCalls;

        FakeOps(File targetDir) {
            this.targetDir = targetDir;
        }

        @Override
        public boolean rename(File from, File to) {
            if (refuseAllRenames) return false;
            if (refuseStagingRenameToTarget
                    && from.getName().contains(".mpsave")
                    && samePath(to, targetDir)) {
                return false;
            }
            return DatabaseTree.REAL_OPS.rename(from, to);
        }

        @Override
        public void copyFile(File from, File to) throws IOException {
            if (failStagingCopies && to.getPath().contains(".mpsave")) {
                throw new IOException("injected copy failure");
            }
            if (isUnder(to, targetDir)) {
                targetCopyCount++;
                if (targetCopyCount >= failTargetCopiesFrom
                        && targetCopyCount <= failTargetCopiesUntil) {
                    throw new IOException("injected copy failure");
                }
            }
            DatabaseTree.REAL_OPS.copyFile(from, to);
        }

        @Override
        public String sha256Tree(File dir) throws IOException {
            if (samePath(dir, targetDir)) {
                targetHashCalls++;
                if (targetHashCalls >= bogusTargetHashFromCall) {
                    return "0000000000000000000000000000000000000000000000000000000000000000";
                }
            }
            return DatabaseTree.REAL_OPS.sha256Tree(dir);
        }

        private static boolean samePath(File a, File b) {
            try {
                return a.getCanonicalPath().equals(b.getCanonicalPath());
            } catch (IOException e) {
                return a.getAbsolutePath().equals(b.getAbsolutePath());
            }
        }

        private static boolean isUnder(File file, File dir) {
            try {
                String filePath = file.getCanonicalPath();
                String dirPath = dir.getCanonicalPath();
                return filePath.startsWith(dirPath + File.separator);
            } catch (IOException e) {
                return false;
            }
        }
    }
}
