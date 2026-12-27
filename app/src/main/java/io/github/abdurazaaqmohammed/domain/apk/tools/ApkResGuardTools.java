package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Resource name obfuscation, deobfuscation, and mapping validation. */
public interface ApkResGuardTools {

    String validateResRootPrefix(String prefix);

    String validateCustomEntryPrefix(String prefix);

    String encodeShortName(int index);

    ApkResMappingSummary parseMapping(String mappingText);

    ApkResObfuscateResult obfuscateResources(File input, File output, String resRootPrefix,
                                             String customEntryPrefix, List<String> keepEntryNames,
                                             boolean cleanMeta, boolean force) throws IOException;

    int restoreResources(File input, File output, File mappingFile, boolean cleanMeta, boolean force) throws IOException;

    default ApkResObfuscateResult obfuscateResources(File input, File output, String resRootPrefix,
                                                     String customEntryPrefix, List<String> keepEntryNames,
                                                     boolean cleanMeta, boolean force, io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress progress) throws IOException {
        return obfuscateResources(input, output, resRootPrefix, customEntryPrefix, keepEntryNames, cleanMeta, force);
    }

    default int restoreResources(File input, File output, File mappingFile, boolean cleanMeta,
                                 boolean force, io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress progress) throws IOException {
        return restoreResources(input, output, mappingFile, cleanMeta, force);
    }
}
