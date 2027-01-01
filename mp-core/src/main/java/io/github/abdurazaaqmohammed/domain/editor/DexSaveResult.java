package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Outcome of one DEX image commit. Pure data.
 * persistedGeneration must be the compiled snapshot generation that the
 * bytes represent, never a live generation read after the write.
 */
public final class DexSaveResult extends SaveResult {

    private final String dexFileName;
    private final long persistedGeneration;

    public DexSaveResult(Status status, Throwable failure,
                         long submittedRevision, long persistedRevision,
                         String dexFileName, long persistedGeneration) {
        super(status, failure, submittedRevision, persistedRevision);
        this.dexFileName = dexFileName;
        this.persistedGeneration = persistedGeneration;
    }

    public String dexFileName() {
        return dexFileName;
    }

    public long persistedGeneration() {
        return persistedGeneration;
    }
}
