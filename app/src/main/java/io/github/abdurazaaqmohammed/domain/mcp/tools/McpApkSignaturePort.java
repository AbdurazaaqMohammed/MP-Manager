package io.github.abdurazaaqmohammed.domain.mcp.tools;

import java.io.File;

/** Port for APK signature and certificate queries used by MCP tools. */
public interface McpApkSignaturePort {

    McpSignatureInfo inspectSignature(File apk);

    /** Short one-line signature description, matching MCP report formatting. */
    String describeSignature(File apk);

    boolean isSigned(File apk);

    boolean hasV1Signature(File apk);

    boolean hasSignatureMaterial(File apk);
}
