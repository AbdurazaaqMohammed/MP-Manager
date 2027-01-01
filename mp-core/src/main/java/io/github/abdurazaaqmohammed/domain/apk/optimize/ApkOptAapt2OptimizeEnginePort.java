package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

/** AAPT2 optimize engine entry with a domain bridge for progress and checkpoints. */
public interface ApkOptAapt2OptimizeEnginePort {
    void validateOptions(String densities, String configurations, String abis,
                         String minSdk, String targetSdk);

    File optimize(File input, ApkOptAapt2Filter options, OptimizeBridge bridge) throws Exception;

    /** Domain mirror of the engine optimize callback. */
    interface OptimizeBridge {
        void checkpoint();

        void setProgress(int done, int total);
    }
}
