package io.github.abdurazaaqmohammed.domain.mcp.tools;

import java.io.File;
import java.util.List;

/** Outcome of rebuilding an APK from an offline dex dump. */
public interface McpJiaguRebuildResult {
    boolean success();

    File outputFile();

    String outputPath();

    long size();

    List<String> logLines();

    String errorMessage();
}
