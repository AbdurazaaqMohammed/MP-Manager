package io.github.abdurazaaqmohammed.domain.files;

import androidx.annotation.Nullable;

/**
 * Extracted from feature/files/AxmlBulkReplaceEngine.java:70-90 (card AXML-1).
 * The canonical constructor, both convenience constructors and both factories
 * keep their signatures.
 */
public record AxmlReplaceOutcome(int filesScanned, int filesChanged, int replacements,
        int skipped, boolean cancelled, boolean failed, @Nullable String error) {
    public AxmlReplaceOutcome(int filesScanned, int filesChanged, int replacements,
            int skipped, boolean cancelled) {
        this(filesScanned, filesChanged, replacements, skipped, cancelled, false, null);
    }

    public AxmlReplaceOutcome(int filesScanned, int filesChanged, int replacements,
            int skipped, boolean cancelled, boolean failed) {
        this(filesScanned, filesChanged, replacements, skipped, cancelled, failed, null);
    }

    public static AxmlReplaceOutcome cancelled(int scanned, int changed, int replacements, int skipped) {
        return new AxmlReplaceOutcome(scanned, changed, replacements, skipped, true);
    }

    public static AxmlReplaceOutcome failure(int scanned, int changed, int replacements, int skipped,
            @Nullable String error) {
        return new AxmlReplaceOutcome(scanned, changed, replacements, skipped, false, true, error);
    }
}