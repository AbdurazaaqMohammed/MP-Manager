package io.github.abdurazaaqmohammed.domain.compare.dex;

import java.io.File;
import java.io.IOException;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.domain.compare.core.EntryTextSource;

/** Export and saved-comparison (.mtcr) port for DEX and ARSC comparisons. */
public interface DexExportPort {

    void moveExportFile(File cacheFile, File targetFile) throws IOException;

    void cleanupStaleExportCache(File cacheDir);

    void deleteQuietly(File file);

    PendingSaveExport newPendingSave(File cacheFile);

    MtcrSession openMtcr(File file, boolean initialArscMode,
                         String currentName1, String currentName2) throws IOException;

    void writeMtcr(MtcrExportRequest request, EntryTextSource source,
                   BooleanSupplier cancelled, CompareProgress progress) throws Exception;
}
