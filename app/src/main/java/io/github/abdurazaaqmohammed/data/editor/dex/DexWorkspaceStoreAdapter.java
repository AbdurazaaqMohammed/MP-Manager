package io.github.abdurazaaqmohammed.data.editor.dex;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.data.DexWorkspaceStore;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexWorkspaceRepository;

/**
 * Adapts the app-wide DexWorkspaceStore to DexWorkspaceRepository.
 * Lease counting, deferred deletes, and result handoff stay in the store.
 * The adapter is stateless, so the composition root may share one instance.
 */
public final class DexWorkspaceStoreAdapter implements DexWorkspaceRepository {

    @Override
    public void initialize(File filesDir) throws IOException {
        DexWorkspaceStore.initialize(filesDir);
    }

    @Override
    public Lease create(File filesDir, String prefix) throws IOException {
        return wrap(DexWorkspaceStore.create(filesDir, prefix));
    }

    @Override
    public Lease retain(File path) {
        return wrap(DexWorkspaceStore.retain(path));
    }

    @Override
    public File workspaceFor(File path) {
        return DexWorkspaceStore.workspaceFor(path);
    }

    @Override
    public void finishResult(File output) {
        DexWorkspaceStore.finishResult(output);
    }

    @Override
    public void keepForResult(File output) {
        DexWorkspaceStore.keepForResult(output);
    }

    @Override
    public void finishEditorInput(File output) {
        DexWorkspaceStore.finishEditorInput(output);
    }

    @Override
    public void deleteWhenUnused(File path) {
        DexWorkspaceStore.deleteWhenUnused(path);
    }

    @Override
    public void cleanup(File filesDir, File cacheDir) {
        DexWorkspaceStore.cleanup(filesDir, cacheDir);
    }

    private static Lease wrap(DexWorkspaceStore.Lease lease) {
        return new Lease() {
            @Override
            public File directory() {
                return lease.directory;
            }

            @Override
            public void close() {
                lease.close();
            }
        };
    }
}
