package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge;

/** Exposes split selection and manifest sanitizing helpers for APK merge. */
public interface ApkOptMergeHelperPort {
    String findBaseSplit(File archive) throws IOException;

    /**
     * Removes split metadata from the manifest of a merged module.
     * Accepts the module object to keep archive library types off this signature.
     */
    void sanitizeMergedModule(Object module) throws Exception;

    /** Returns the default engine-backed implementation. */
    static ApkOptMergeHelperPort defaultInstance() {
        return new ApkOptEngineBridge();
    }
}
