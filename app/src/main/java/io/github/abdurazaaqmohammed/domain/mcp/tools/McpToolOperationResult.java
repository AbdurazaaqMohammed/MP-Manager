package io.github.abdurazaaqmohammed.domain.mcp.tools;

import java.io.File;

/** Typed outcome for APK build or signing operations. */
public interface McpToolOperationResult {
    boolean success();

    File outputFile();

    String outputPath();

    long size();

    String errorMessage();
}
