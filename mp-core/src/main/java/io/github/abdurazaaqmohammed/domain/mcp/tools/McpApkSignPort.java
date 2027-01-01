package io.github.abdurazaaqmohammed.domain.mcp.tools;

import java.io.File;

/** Port for non-interactive APK signing used by MCP tools. */
public interface McpApkSignPort {

    /** Signs with the user's saved key when configured, otherwise the default debug key file. */
    McpToolOperationResult signWithDefaultKey(File input, File output);

    McpToolOperationResult signWithKey(File keyFile, String password, File input, File output);

    McpToolOperationResult signWithKey(File keyFile, String password, File input, File output,
                                      boolean v1, boolean v2, boolean v3, boolean v4);

    /** Default sibling output path with {@code -signed.apk} suffix. */
    String defaultSignedPath(File input);
}
