package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

/** Single-folder compiles from a decompiled tree (resources.arsc or classes dex). */
public interface ApkOptFolderCompilePort {
    ApkOptFolderKind kindOf(File folder);

    boolean isResourceFolder(File folder);

    boolean isSmaliFolder(File folder);

    String dexNameFor(String smaliDirName);

    File findManifest(File folder);

    File resolveCompileResDir(File folder);

    File compileResources(File resFolder, ApkOptLogCallback logger,
                          ApkOptTaskControl control) throws Exception;

    File compileSmali(File smaliDir, ApkOptLogCallback logger) throws Exception;
}
