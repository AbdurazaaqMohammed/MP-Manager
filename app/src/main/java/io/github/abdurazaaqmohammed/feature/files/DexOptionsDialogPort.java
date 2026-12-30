package io.github.abdurazaaqmohammed.feature.files;

import java.io.File;

/** Port that shows the dex options dialog. ui.main supplies the implementation. */
public interface DexOptionsDialogPort {
    void showDexOptionsDialog(File dexFile, File zipFile, String entryPath, String displayName);
}
