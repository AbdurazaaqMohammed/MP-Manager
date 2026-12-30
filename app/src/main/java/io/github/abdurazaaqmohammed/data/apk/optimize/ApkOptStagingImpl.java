package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptStagingEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptStagingPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptStagingProgress;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/** Cache staging and elevated publish adapter for APK decompile output. */
public final class ApkOptStagingImpl implements ApkOptStagingPort {
    private final Context context;
    private final ApkOptStagingEnginePort stagingEngine;

    public ApkOptStagingImpl(Context context, ApkOptStagingEnginePort stagingEngine) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        this.stagingEngine = stagingEngine;
    }

    @Override
    public File createStageDir() throws IOException {
        return stagingEngine.createStageDir();
    }

    @Override
    public void cleanupStageDir(File stageDir) {
        stagingEngine.cleanupStageDir(stageDir);
    }

    @Override
    public int measureFileCount(File staged) {
        return FileUtils.measure(staged, 200000).files;
    }

    @Override
    public void publishStageDir(File staged, File destination,
                                ApkOptStagingProgress progress,
                                ApkOptTaskControl control) throws IOException {
        stagingEngine.publishStageDir(staged, destination, progress, control);
    }
}
