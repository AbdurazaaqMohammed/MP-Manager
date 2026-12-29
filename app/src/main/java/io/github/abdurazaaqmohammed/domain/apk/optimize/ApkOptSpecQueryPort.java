package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge;

/** Exposes APK spec scanning, density bucketing, and filter splitting helpers. */
public interface ApkOptSpecQueryPort {
    ApkOptSpecs scanSpecs(File apk) throws IOException;

    String densityBucket(int dpi);

    List<String> split(String csv);

    /** Returns the default engine-backed implementation. */
    static ApkOptSpecQueryPort defaultInstance() {
        return new ApkOptEngineBridge();
    }
}
