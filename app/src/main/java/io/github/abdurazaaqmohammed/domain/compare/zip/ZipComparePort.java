package io.github.abdurazaaqmohammed.domain.compare.zip;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.domain.compare.core.FilePair;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** ZIP/APK/JAR archive comparison and nested entry extraction port. */
public interface ZipComparePort {

    ZipDiffResult compareArchives(File zip1, File zip2, TransferControl control,
                                  CompareProgress progress) throws Exception;

    FilePair extractPairToTemp(File appCacheDir, File zip1, File zip2, String entryName,
                               TransferControl control, CompareProgress progress) throws Exception;

    boolean looksBinary(File file);

    boolean pairLooksBinary(FilePair pair);

    boolean isCmpZipTemp(File appCacheDir, File file);

    void deleteOwnedTemp(File appCacheDir, File file);

    void deleteQuietly(File file);
}
