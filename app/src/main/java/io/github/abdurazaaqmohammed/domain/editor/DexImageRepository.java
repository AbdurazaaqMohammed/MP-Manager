package io.github.abdurazaaqmohammed.domain.editor;

import java.util.concurrent.CompletableFuture;

/**
 * Storage for final DEX bytes. One implementation per DEX family.
 * Implementations serialize requests per document id and complete off the
 * UI thread. Completion follows the SaveDocument rules: the caller compares
 * the document revision with submittedRevision before markSaved.
 */
public interface DexImageRepository {

    /**
     * Commits the compiled image identified by the snapshot.
     * The persisted generation must equal the snapshot generation.
     */
    CompletableFuture<DexSaveResult> commitImage(DexImageSnapshot snapshot);
}
