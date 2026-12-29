package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge;

/** Exposes cache staging and elevated publish operations for decompile output. */
public interface ApkOptStagingEnginePort {
    File createStageDir() throws IOException;

    void cleanupStageDir(File stageDir);

    void publishStageDir(File staged, File destination, ApkOptStagingProgress progress,
                         ApkOptTaskControl control) throws IOException;

    /** Returns the default engine-backed implementation. */
    static ApkOptStagingEnginePort defaultInstance() {
        return new ApkOptEngineBridge();
    }
}
