package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

/** Exposes folder compile path and naming helpers through a domain contract. */
public interface ApkOptFolderHelperPort {
    String dexNameFor(String smaliDirName);

    File findManifest(File folder);

    File resolveCompileResDir(File folder);
}
