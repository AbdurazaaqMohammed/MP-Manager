package io.github.abdurazaaqmohammed.domain.editor;

import java.util.concurrent.CompletableFuture;
import java.nio.file.Path;

/**
 * Explicit save for text and paged text documents.
 * The data layer implements this interface. Never sets savedRevision itself.
 * On success, the session holder calls markSaved with the persisted revision.
 */
public interface DocumentRepository {

    /**
     * Saves a snapshot of the document.
     * The returned future completes with a SaveResult.
     */
    CompletableFuture<SaveResult> save(DocumentSnapshot snapshot);

    /**
     * Writes a copy to the target path. Never sets savedRevision.
     */
    CompletableFuture<SaveResult> saveCopy(DocumentSnapshot snapshot, Path target);
}
