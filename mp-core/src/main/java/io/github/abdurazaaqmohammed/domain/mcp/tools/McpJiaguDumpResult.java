package io.github.abdurazaaqmohammed.domain.mcp.tools;

import java.io.File;
import java.util.List;

/** Outcome of a memory dump of protected application dex files. */
public interface McpJiaguDumpResult {
    boolean success();

    File outputDir();

    List<String> dexFiles();

    List<String> logLines();

    String errorMessage();
}
