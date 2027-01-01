package io.github.abdurazaaqmohammed.domain.compare.dex;

import java.io.File;
import java.io.IOException;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.domain.compare.core.EntryTextSource;

/**
 * Export port with pure-JVM file operations and save coordination. Use it only
 * when the engine-backed port is not bound yet. The MTCR methods throw because
 * archive IO needs the engine-backed port.
 */
public final class DexExportFallback implements DexExportPort {

    @Override
    public void moveExportFile(File cacheFile, File targetFile) throws IOException {
        DexExportFileOps.moveExportFile(cacheFile, targetFile);
    }

    @Override
    public void cleanupStaleExportCache(File cacheDir) {
        DexExportFileOps.cleanupStaleExportCache(cacheDir);
    }

    @Override
    public void deleteQuietly(File f) {
        DexExportFileOps.deleteQuietly(f);
    }

    @Override
    public PendingSaveExport newPendingSave(File cacheFile) {
        return new PendingSaveHandle(cacheFile);
    }

    @Override
    public MtcrSession openMtcr(File file, boolean initialArscMode,
                                String currentName1, String currentName2) throws IOException {
        throw new IllegalStateException("MTCR IO needs the engine-backed export port");
    }

    @Override
    public void writeMtcr(MtcrExportRequest request, EntryTextSource source,
                          BooleanSupplier cancelled, CompareProgress progress) throws Exception {
        throw new IllegalStateException("MTCR IO needs the engine-backed export port");
    }
}
