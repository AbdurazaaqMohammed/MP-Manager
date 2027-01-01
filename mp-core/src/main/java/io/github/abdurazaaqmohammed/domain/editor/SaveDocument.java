package io.github.abdurazaaqmohammed.domain.editor;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Explicit save use case. One instance serves one session.
 * Captures the document snapshot at the user action and passes it to the
 * repository. The repository owns the storage mutation.
 * On completion, apply the frozen UI-completion rule: mark the document
 * saved only when the current revision still equals the submitted
 * revision. A failed, cancelled, or stale completion leaves it dirty.
 */
public final class SaveDocument {

    private final EditorSession session;
    private final DocumentRepository repository;

    public SaveDocument(EditorSession session, DocumentRepository repository) {
        this.session = Objects.requireNonNull(session, "session");
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    /**
     * Runs one explicit save. Returns the future that carries the result
     * to the session holder. The holder owns the future, so completion
     * survives recreation. No other path persists the document.
     */
    public CompletableFuture<SaveResult> save() {
        EditorDocument document = session.document();
        // Capture the snapshot at the user action, not at completion.
        DocumentSnapshot snapshot = document.snapshot();
        return repository.save(snapshot)
                .handle((result, error) -> error != null
                        ? failed(snapshot.revision(), error)
                        : result)
                .thenApply(result -> {
                    applyCompletionRule(document, result);
                    return result;
                });
    }

    /**
     * Frozen completion rule. Mark saved only for SAVED or NOT_MODIFIED
     * when the revision still matches the submitted revision. FAILED,
     * CANCELLED, and stale completions leave the document dirty.
     */
    private void applyCompletionRule(EditorDocument document, SaveResult result) {
        SaveResult.Status status = result.status();
        if (status != SaveResult.Status.SAVED
                && status != SaveResult.Status.NOT_MODIFIED) {
            return;
        }
        if (document.revision() == result.submittedRevision()) {
            // markSaved is only-forward. An older persisted revision
            // cannot un-save a newer state.
            session.markSaved(result.persistedRevision());
        }
    }

    /**
     * Converts an exceptionally completed repository future into a typed
     * FAILED result. Repositories convert storage failures themselves;
     * this guard covers one that completes exceptionally instead.
     */
    private static SaveResult failed(long submittedRevision, Throwable error) {
        return new SaveResult(SaveResult.Status.FAILED, error, submittedRevision, -1L);
    }
}
