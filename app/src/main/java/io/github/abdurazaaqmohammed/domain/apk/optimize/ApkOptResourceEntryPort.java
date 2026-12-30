package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

/** Exposes AAPT2 resource entry classification and output path helpers. */
public interface ApkOptResourceEntryPort {
    File unusedResourceOutputDir(File input);

    boolean isBinaryXmlEntry(String name);

    boolean isCopiedResourceEntry(String name);
}
