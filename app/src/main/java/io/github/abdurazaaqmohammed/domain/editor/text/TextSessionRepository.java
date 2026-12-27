package io.github.abdurazaaqmohammed.domain.editor.text;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** Defines storage operations for text editor sessions. */
public interface TextSessionRepository {

    /** Saves the session record asynchronously. */
    CompletableFuture<Void> persist(TextSessionRecord record);

    /** Returns the session record for the source key when one exists. */
    Optional<TextSessionRecord> restore(String sourceKey);

    /** Deletes the session record for the source key. */
    void clear(String sourceKey);
}
