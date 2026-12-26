package io.github.abdurazaaqmohammed.data.editor.dex;

import java.io.File;
import java.io.IOException;

/**
 * File layout capability for one DEX workspace.
 * Locates the final DEX file and the sidecar JSON for one workspace
 * root. The repository owns the write sequence; this seam only names
 * files, so tests can use a plain temp directory.
 */
public interface DexWorkspaceLayout {

    /** The final DEX file for the given file name, for example "classes.dex". */
    File dexFile(String dexFileName);

    /** The sidecar JSON that lists deleted classes per DEX file. */
    File deletedClassesJson();
}
