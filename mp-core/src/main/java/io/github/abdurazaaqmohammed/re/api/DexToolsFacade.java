package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;

import java.io.File;

import androidx.annotation.Nullable;

/**
 * Host-facing facade over the domain's dex tool session. The host constructs
 * it once per pane through {@link ReGateway#newDexTools} and drives the
 * dialog flows through these three calls; the domain owns everything behind
 * them.
 */
public interface DexToolsFacade {

    /** Shows the dex options dialog for {@code dexFile}. */
    void showDexOptionsDialog(File dexFile, @Nullable File zipFile,
                              @Nullable String entryPath, @Nullable String displayName);

    /** Handles a click on a staged zip entry that may be a dex. */
    void handleZipEntryClick(ZipEntryInfo zipEntry);

    /** Opens the dex+ browser inside a browsable archive. */
    void openDexPlusInZip(File zipFile, @Nullable String preselected);

    /** Opens the dex+ browser for the given staged dex paths. */
    void openDexPlusFiles(java.util.List<String> paths, @Nullable Integer openTab,
                          @Nullable File zipFile, @Nullable String entryPath);

    /** Opens the dex+ browser for the given staged dex paths (java mode variant). */
    void openDexPlusFiles(java.util.List<String> paths, @Nullable Integer openTab,
                          @Nullable File zipFile, @Nullable String entryPath, boolean javaMode);

    /** Host callback mirroring the domain's open-with contract. */
    interface OpenWith {
        void open(File file, String fileName);

        default void open(File file, String fileName, File zipFile, String zipEntryPath) {
            open(file, fileName);
        }

        default void openWithDefaults(File file, String name, File archive, String entry,
                                      Runnable fallback) {
            fallback.run();
        }
    }
}
