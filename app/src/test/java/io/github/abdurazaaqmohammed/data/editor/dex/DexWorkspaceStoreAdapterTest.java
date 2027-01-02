package io.github.abdurazaaqmohammed.data.editor.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import io.github.abdu.domain.editor.dex.DexWorkspaceRepository;
import io.github.abdu.data.editor.dex.DexWorkspaceStoreAdapter;

/**
 * Contract check: the adapter delegates claims, lookups, and no-op
 * releases to the real DexWorkspaceStore on a temp files directory.
 * Plain JUnit4 on the JVM. No Android, no mocks.
 */
public class DexWorkspaceStoreAdapterTest {

    /** Files directory fresh per test; deleteOnExit cleans up. */
    private static File newFilesDir() throws IOException {
        File dir = Files.createTempDirectory("dwsa-files").toFile();
        dir.deleteOnExit();
        return dir;
    }

    @Test
    public void createClaimsWorkspaceUntilLeaseCloses() throws Exception {
        File filesDir = newFilesDir();
        DexWorkspaceRepository store = new DexWorkspaceStoreAdapter();
        store.initialize(filesDir);
        DexWorkspaceRepository.Lease lease =
                store.create(filesDir, DexWorkspaceRepository.EDITOR_PREFIX);
        assertNotNull(lease);
        assertTrue(lease.directory().isDirectory());
        assertTrue(lease.directory().getName().startsWith(DexWorkspaceRepository.EDITOR_PREFIX));
        assertEquals(lease.directory(), store.workspaceFor(lease.directory()));
        lease.close();
        lease.close();
    }

    @Test
    public void pathsOutsideAnyWorkspaceAreNoOps() throws Exception {
        File filesDir = newFilesDir();
        DexWorkspaceRepository store = new DexWorkspaceStoreAdapter();
        store.initialize(filesDir);
        File outside = new File(filesDir, "outside.dex");
        assertTrue(outside.createNewFile());
        DexWorkspaceRepository.Lease lease = store.retain(outside);
        assertNull(lease.directory());
        lease.close();
        store.keepForResult(outside);
        store.finishEditorInput(outside);
        store.finishResult(outside);
        store.deleteWhenUnused(outside);
        assertTrue(outside.isFile());
    }
}
