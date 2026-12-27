package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;

/** Stages decompile output in app cache and publishes it to public storage. */
public interface ApkOptStagingPort {
    File createStageDir() throws IOException;

    void cleanupStageDir(File stageDir);

    /** File count used for item-count progress while publishing a staged folder. */
    int measureFileCount(File staged);

    void publishStageDir(File staged, File destination, ApkOptStagingProgress progress,
                         ApkOptTaskControl control) throws IOException;
}
