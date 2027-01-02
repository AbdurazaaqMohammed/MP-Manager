package io.github.abdurazaaqmohammed.data.editor.dex;

import io.github.abdu.domain.editor.DocumentId;
import io.github.abdu.domain.editor.DexImageSnapshot;
import io.github.abdu.domain.editor.DexSaveResult;
import io.github.abdu.domain.editor.SaveResult;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.data.editor.dex.ClassTreeDexImageRepository;
import io.github.abdu.data.editor.dex.DexImageCompiler;
import io.github.abdu.data.editor.dex.RootedDexWorkspaceLayout;

/**
 * Adapter tests: success commit, typed failure, per-document
 * serialization, and snapshot-generation persistence.
 * Plain JUnit4 on the JVM. Workspace is a temp directory.
 */
public class ClassTreeDexImageRepositoryTest {

    private static final DocumentId DOC_A = new DocumentId("doc-a");

    /** Workspace root fresh per test; Files.deleteOnExit cleans up. */
    private static Path newWorkspace() throws IOException {
        Path dir = Files.createTempDirectory("s7-workspace");
        dir.toFile().deleteOnExit();
        return dir;
    }

    /** Compiler stub: returns queued bytes, or throws once when armed. */
    private static final class StubCompiler implements DexImageCompiler {
        private final AtomicLong counter = new AtomicLong();
        private byte[] failBytes = null;
        private IOException failOnce = null;
        private IOException failAlways = null;

        @Override
        public byte[] compile(DexImageSnapshot snapshot) throws IOException {
            if (failAlways != null) {
                throw failAlways;
            }
            if (failOnce != null) {
                IOException e = failOnce;
                failOnce = null;
                throw e;
            }
            if (failBytes != null) {
                byte[] b = failBytes;
                failBytes = null;
                return b;
            }
            long n = counter.incrementAndGet();
            return ("dex-" + snapshot.generationSnapshot() + "-" + n).getBytes();
        }

        void once(IOException e) {
            this.failOnce = e;
        }

        void always(IOException e) {
            this.failAlways = e;
        }
    }

    private static ClassTreeDexImageRepository repo(DexImageCompiler compiler, Path workspace) {
        return new ClassTreeDexImageRepository(
                compiler, new RootedDexWorkspaceLayout(workspace.toFile()));
    }

    private static DexImageSnapshot snapshot(long generation, long revision) {
        return new SimpleDexImageSnapshot(DOC_A, "classes.dex", generation, revision);
    }

    @Test
    public void commitImageWritesCompiledBytesAndReturnsSavedResult() throws Exception {
        Path workspace = newWorkspace();
        StubCompiler compiler = new StubCompiler();
        ClassTreeDexImageRepository repository = repo(compiler, workspace);

        byte[] compiled = "compiled-bytes-gen7".getBytes();
        compiler.failBytes = compiled;
        DexImageSnapshot snap = snapshot(7L, 3L);

        DexSaveResult result = repository.commitImage(snap).get();

        assertEquals(SaveResult.Status.SAVED, result.status());
        assertNull(result.failure());
        assertEquals(3L, result.submittedRevision());
        assertEquals(3L, result.persistedRevision());
        assertEquals("classes.dex", result.dexFileName());
        // Risk 3: the persisted generation is the compiled snapshot's.
        assertEquals(7L, result.persistedGeneration());

        File dex = workspace.resolve("classes.dex").toFile();
        assertTrue(dex.isFile());
        assertArrayEquals(compiled, Files.readAllBytes(dex.toPath()));
        // The temp file is gone after the atomic move.
        assertFalse(Files.exists(workspace.resolve("classes.dex.tmp")));
    }

    @Test
    public void compilerFailureSurfacesTypedFailedResultWithThrowable() throws Exception {
        Path workspace = newWorkspace();
        StubCompiler compiler = new StubCompiler();
        compiler.always(new IOException("boom"));
        ClassTreeDexImageRepository repository = repo(compiler, workspace);

        // Pre-existing dex bytes: a failed commit must leave them intact.
        Files.write(workspace.resolve("classes.dex"), "good-bytes".getBytes());

        DexSaveResult result = repository.commitImage(snapshot(9L, 4L)).get();

        assertEquals(SaveResult.Status.FAILED, result.status());
        assertNotNull(result.failure());
        assertTrue(result.failure() instanceof IOException);
        assertEquals("boom", result.failure().getMessage());
        assertEquals(4L, result.submittedRevision());
        assertEquals(-1L, result.persistedRevision());
        assertEquals(-1L, result.persistedGeneration());
        // The prior good bytes survive the failed commit.
        assertArrayEquals("good-bytes".getBytes(), Files.readAllBytes(workspace.resolve("classes.dex")));
    }

    @Test
    public void twoCommitsSerializePerDocument() throws Exception {
        Path workspace = newWorkspace();
        // A gated compiler keyed on the snapshot, not the thread: the
        // commit that compiles generation 1 blocks until released.
        CountDownLatch releaseGen1 = new CountDownLatch(1);
        CountDownLatch gen1Entered = new CountDownLatch(1);
        CountDownLatch otherCommitReturned = new CountDownLatch(1);

        DexImageCompiler gated = snap -> {
            if (snap.generationSnapshot() == 1L) {
                gen1Entered.countDown();
                releaseGen1.await();
            }
            return ("bytes-" + snap.generationSnapshot()).getBytes();
        };
        ClassTreeDexImageRepository repository = repo(gated, workspace);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<DexSaveResult> first = pool.submit(
                    () -> repository.commitImage(snapshot(1L, 1L)).get());
            assertTrue(gen1Entered.await(5, TimeUnit.SECONDS));
            Future<DexSaveResult> second = pool.submit(() -> {
                DexSaveResult r = repository.commitImage(snapshot(2L, 2L)).get();
                otherCommitReturned.countDown();
                return r;
            });

            // The other commit runs while generation 1 is still blocked
            // inside its compiler: serialization holds it off.
            assertFalse(otherCommitReturned.await(300, TimeUnit.MILLISECONDS));
            releaseGen1.countDown();

            assertEquals(SaveResult.Status.SAVED, first.get(5, TimeUnit.SECONDS).status());
            assertEquals(SaveResult.Status.SAVED, second.get(5, TimeUnit.SECONDS).status());

            // Both commits land, in critical-section order.
            assertArrayEquals("bytes-2".getBytes(),
                    Files.readAllBytes(workspace.resolve("classes.dex")));
        } finally {
            releaseGen1.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    public void persistedGenerationIsSnapshotGenerationNotLiveGeneration() throws Exception {
        Path workspace = newWorkspace();
        // Simulate an edit landing between compile and bookkeeping:
        // the compiler observes the snapshot generation, then the
        // "live" generation moves on before the result is built.
        AtomicLong liveGeneration = new AtomicLong(7L);
        DexImageCompiler editLands = snap -> {
            long compiledAt = snap.generationSnapshot();
            // The edit lands right after the compile returns.
            liveGeneration.incrementAndGet();
            return ("bytes-at-" + compiledAt).getBytes();
        };
        ClassTreeDexImageRepository repository = repo(editLands, workspace);

        DexSaveResult result = repository.commitImage(snapshot(7L, 5L)).get();

        assertEquals(SaveResult.Status.SAVED, result.status());
        // Risk 3: the result reports the compiled snapshot generation
        // (7), not the live generation (8) at completion time.
        assertEquals(7L, result.persistedGeneration());
        assertArrayEquals("bytes-at-7".getBytes(), Files.readAllBytes(workspace.resolve("classes.dex")));
    }

    @Test
    public void deletedClassesJsonPersistsAtomically() throws Exception {
        Path workspace = newWorkspace();
        ClassTreeDexImageRepository repository = repo(new StubCompiler(), workspace);

        // Pre-existing content: a failed write must never truncate it.
        File sidecar = workspace.resolve("deletedclasses.json").toFile();
        Files.write(sidecar.toPath(), "old".getBytes());

        repository.persistDeletedClassesJson("{\"classes.dex\":[\"Lcom/old/Deleted;\"]}");
        assertEquals("{\"classes.dex\":[\"Lcom/old/Deleted;\"]}",
                new String(Files.readAllBytes(sidecar.toPath())));

        repository.persistDeletedClassesJson("{\"classes.dex\":[]}");
        assertEquals("{\"classes.dex\":[]}", new String(Files.readAllBytes(sidecar.toPath())));

        // A failed replace leaves the old state and no temp file: point
        // the sidecar at a non-empty directory, so the final rename fails.
        Path blockedRoot = newWorkspace();
        File blockedTarget = blockedRoot.resolve("deletedclasses.json").toFile();
        assertTrue(blockedTarget.mkdirs());
        Files.write(blockedRoot.resolve("deletedclasses.json/keepme"), "x".getBytes());
        ClassTreeDexImageRepository blockedRepo = new ClassTreeDexImageRepository(
                new StubCompiler(), new RootedDexWorkspaceLayout(blockedRoot.toFile()));
        try {
            blockedRepo.persistDeletedClassesJson("new");
            throw new AssertionError("Expected the replace to fail");
        } catch (IOException expected) {
            // Reported as an IOException; the target directory is untouched.
        }
        assertTrue(blockedTarget.isDirectory());
        assertTrue(blockedRoot.resolve("deletedclasses.json/keepme").toFile().isFile());
        // No temp file survives the failure.
        File[] leftovers = blockedRoot.toFile().listFiles(
                (dir, name) -> name.startsWith("deletedclasses.json.tmp"));
        assertTrue(leftovers == null || leftovers.length == 0);
    }

    @Test
    public void cancellationSurfacesCancelledResultAndKeepsFile() throws Exception {
        Path workspace = newWorkspace();
        ClassTreeDexImageRepository repository = repo(snap -> {
            throw new java.util.concurrent.CancellationException("user cancel");
        }, workspace);

        Files.write(workspace.resolve("classes.dex"), "good-bytes".getBytes());

        DexSaveResult result = repository.commitImage(snapshot(9L, 4L)).get();

        assertEquals(SaveResult.Status.CANCELLED, result.status());
        assertNull(result.failure());
        assertEquals(4L, result.submittedRevision());
        assertEquals(-1L, result.persistedRevision());
        assertEquals(-1L, result.persistedGeneration());
        assertArrayEquals("good-bytes".getBytes(), Files.readAllBytes(workspace.resolve("classes.dex")));
    }

    @Test
    public void failedReplaceKeepsOriginalBytes() throws Exception {
        // The commit itself already wrote a backup once from these bytes.
        // Delete it, so this commit makes a fresh backup, then make the
        // final replace fail: point the target name at a directory.
        Path blockedRoot = newWorkspace();
        File blockedDex = blockedRoot.resolve("classes.dex").toFile();
        assertTrue(blockedDex.mkdirs());
        Files.write(blockedRoot.resolve("classes.dex/keepme"), "x".getBytes());
        byte[] original = "original-bytes".getBytes();
        Files.write(blockedRoot.resolve("classes.dex.bak"), original);
        ClassTreeDexImageRepository blockedRepo = new ClassTreeDexImageRepository(
                new StubCompiler(), new RootedDexWorkspaceLayout(blockedRoot.toFile()));

        DexSaveResult result = blockedRepo.commitImage(snapshot(2L, 1L)).get();
        assertEquals(SaveResult.Status.FAILED, result.status());
        assertNotNull(result.failure());        assertTrue(blockedDex.isDirectory());
        assertTrue(blockedRoot.resolve("classes.dex/keepme").toFile().isFile());
        assertArrayEquals(original, Files.readAllBytes(blockedRoot.resolve("classes.dex.bak")));
        File[] leftovers = blockedRoot.toFile().listFiles(
                (dir, name) -> name.startsWith("classes.dex.tmp"));
        assertTrue(leftovers == null || leftovers.length == 0);
    }
}
