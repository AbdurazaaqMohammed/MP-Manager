package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

import io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge;

/** Exposes AAPT2 resource entry classification and output path helpers. */
public interface ApkOptResourceEntryPort {
    File unusedResourceOutputDir(File input);

    boolean isBinaryXmlEntry(String name);

    boolean isCopiedResourceEntry(String name);

    /** Returns the default engine-backed implementation. */
    static ApkOptResourceEntryPort defaultInstance() {
        return new ApkOptEngineBridge();
    }
}
