package io.github.abdurazaaqmohammed.feature.files;

import java.io.File;

/**
 * Ui-side file operations that the file opener may invoke.
 * Implemented by the ui layer; the opener depends on this port only.
 */
public interface FileOpsPort {

    /**
     * Shows the dex entry options dialog for one zip or dex entry.
     */
    void showDexOptionsDialog(File dexFile, File zipFile, String entryPath,
                              String displayName);
}