package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

/** Resource-only AAPT2 decompile (xmltree text XML plus copied raw resources and dumps). */
public interface ApkOptAapt2DecompilePort {
    ApkOptDecompileResult decompileResources(File input, ApkOptLogCallback logger,
                                             ApkOptProgressCallback progress,
                                             ApkOptTaskControl control) throws Exception;

    ApkOptDecompileResult decompileResourcesInto(File input, File decompiledFolder,
                                                 ApkOptLogCallback logger,
                                                 ApkOptProgressCallback progress,
                                                 ApkOptTaskControl control) throws Exception;

    File unusedResourceOutputDir(File input);

    boolean isBinaryXmlEntry(String name);

    boolean isCopiedResourceEntry(String name);
}
