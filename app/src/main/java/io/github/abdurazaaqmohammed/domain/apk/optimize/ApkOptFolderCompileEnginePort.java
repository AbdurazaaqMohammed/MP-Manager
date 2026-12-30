package io.github.abdurazaaqmohammed.domain.apk.optimize;

import com.reandroid.apk.APKLogger;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

import java.io.File;

/** Single-folder compile entries of the folder compile engine. */
public interface ApkOptFolderCompileEnginePort {
    ApkOptFolderKind kindOf(File folder);

    boolean isResourceFolder(File folder);

    boolean isSmaliFolder(File folder);

    File compileResources(File resFolder, APKLogger logger, TransferControl control)
            throws Exception;

    File compileSmali(File smaliDir, APKLogger logger) throws Exception;
}
