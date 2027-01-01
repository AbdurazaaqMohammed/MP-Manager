package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Read-only DEX image state for one save request.
 * The generation snapshot identifies the compiled model state; the data
 * layer must persist exactly this generation, never a later live read.
 */
public interface DexImageSnapshot {

    DocumentId documentId();

    /** The DEX file name inside the workspace, for example "classes.dex". */
    String dexFileName();

    /** The model generation captured when the save was requested. */
    long generationSnapshot();

    /** The document revision captured when the save was requested. */
    long baseRevision();
}
