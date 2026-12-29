package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

import io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge;

/** Exposes folder compile path and naming helpers through a domain contract. */
public interface ApkOptFolderHelperPort {
    String dexNameFor(String smaliDirName);

    File findManifest(File folder);

    File resolveCompileResDir(File folder);

    /** Returns the default engine-backed implementation. */
    static ApkOptFolderHelperPort defaultInstance() {
        return new ApkOptEngineBridge();
    }
}
