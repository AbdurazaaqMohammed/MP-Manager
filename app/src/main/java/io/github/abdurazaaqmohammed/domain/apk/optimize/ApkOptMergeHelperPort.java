package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;

/** Exposes split selection and manifest sanitizing helpers for APK merge. */
public interface ApkOptMergeHelperPort {
    String findBaseSplit(File archive) throws IOException;

    /**
     * Removes split metadata from the manifest of a merged module.
     * Accepts the module object to keep archive library types off this signature.
     */
    void sanitizeMergedModule(Object module) throws Exception;
}
