package io.github.abdu.domain.apk.optimize;

import com.reandroid.apk.APKLogger;

import io.github.abdu.util.io.TransferControl;

import java.io.File;

/** Resource-only decompile entries of the AAPT2 decompile engine. */
public interface ApkOptDecompileEnginePort {
    ApkOptDecompileResult decompileResources(File input, APKLogger logger, TransferControl control)
            throws Exception;

    ApkOptDecompileResult decompileResourcesInto(File input, File decompiledFolder, APKLogger logger,
                                                 TransferControl control) throws Exception;
}
