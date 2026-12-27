package io.github.abdurazaaqmohammed.data.editor.dex;

import io.github.abdurazaaqmohammed.domain.editor.DocumentId;
import io.github.abdurazaaqmohammed.domain.editor.DexImageSnapshot;

/**
 * Plain data DexImageSnapshot for JVM tests and adapter wiring.
 * Holds only the values the frozen contract names. No Android types.
 */
public final class SimpleDexImageSnapshot implements DexImageSnapshot {

    private final DocumentId documentId;
    private final String dexFileName;
    private final long generationSnapshot;
    private final long baseRevision;

    public SimpleDexImageSnapshot(DocumentId documentId, String dexFileName,
                                  long generationSnapshot, long baseRevision) {
        this.documentId = documentId;
        this.dexFileName = dexFileName;
        this.generationSnapshot = generationSnapshot;
        this.baseRevision = baseRevision;
    }

    @Override
    public DocumentId documentId() {
        return documentId;
    }

    @Override
    public String dexFileName() {
        return dexFileName;
    }

    @Override
    public long generationSnapshot() {
        return generationSnapshot;
    }

    @Override
    public long baseRevision() {
        return baseRevision;
    }
}
