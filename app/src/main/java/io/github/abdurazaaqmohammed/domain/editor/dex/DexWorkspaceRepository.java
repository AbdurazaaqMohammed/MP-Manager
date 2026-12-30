package io.github.abdurazaaqmohammed.domain.editor.dex;

import java.io.File;
import java.io.IOException;

/**
 * Domain-owned contract for the DEX editor's private workspace storage.
 * Pure Java seam over the data workspace store.
 * A caller claims a workspace directory with a lease.
 * The caller releases the claim with {@link Lease#close()}.
 */
public interface DexWorkspaceRepository {

    /** Root directory name that holds every DEX workspace under filesDir. */
    String ROOT_NAME = "dex_workspaces";

    /** Workspace kind that belongs to one DEX editor session. */
    String EDITOR_PREFIX = "dex_editor_";

    /** Points the store at the application files directory. */
    void initialize(File filesDir) throws IOException;

    /** Creates a claimed workspace of the given kind and returns its lease. */
    Lease create(File filesDir, String prefix) throws IOException;

    /** Claims the workspace that owns the given path, or claims nothing. */
    Lease retain(File path);

    /** Claims the workspace that holds the given result, or claims nothing. */
    Lease takeResult(File output);

    /** Returns the workspace directory that owns the given path, or null. */
    File workspaceFor(File path);

    /** Releases the result handoff claim for the given output path. */
    void finishResult(File output);

    /** Keeps the workspace for the given output alive through the result. */
    void keepForResult(File output);

    /** Marks editor input for the given output as finished. */
    void finishEditorInput(File output);

    /** Deletes the owning workspace after its last lease releases. */
    void deleteWhenUnused(File path);

    /** Purges orphaned workspaces under the given roots. */
    void cleanup(File filesDir, File cacheDir);

    /** True while any lease still claims the workspace that owns the path. */
    boolean isInUse(File path);

    /** Records the source archive path for a claimed workspace directory. */
    void recordArchive(File directory, File archive) throws IOException;

    /** Returns the recorded source archive for a staged file, or null. */
    File archiveFor(File staged);

    /** Workspace kind used for extraction scratch space. Matches the store constant. */
    String EXTRACT_PREFIX = "extract_";

    /** Claim on one workspace directory. Close it to release the claim. */
    interface Lease extends AutoCloseable {

        /** The claimed workspace directory. Null when nothing was claimed. */
        File directory();

        /** Releases the claim. Safe to call twice. */
        @Override
        void close();
    }
}
