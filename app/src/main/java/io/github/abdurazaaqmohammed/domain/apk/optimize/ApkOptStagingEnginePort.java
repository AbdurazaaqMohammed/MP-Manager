package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;

/** Exposes cache staging and elevated publish operations for decompile output. */
public interface ApkOptStagingEnginePort {
    File createStageDir() throws IOException;

    void cleanupStageDir(File stageDir);

    void publishStageDir(File staged, File destination, ApkOptStagingProgress progress,
                         ApkOptTaskControl control) throws IOException;
}
