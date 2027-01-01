package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.File;
import java.io.IOException;

/** Framework availability, extraction, and download entries of the framework engine. */
public interface FrameworkEnginePort {
    int defaultFrameworkApi();

    int resolveFrameworkIndex(int[] versions, int savedVersion);

    boolean isFrameworkAvailable(int apiLevel);

    File ensureFrameworkExtracted(int apiLevel) throws IOException;

    void downloadFrameworks(OperationProgress progress) throws IOException;
}
