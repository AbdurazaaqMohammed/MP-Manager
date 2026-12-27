package io.github.abdurazaaqmohammed.domain.mcp.tools;

import java.io.File;
import java.util.List;

/** Pure value APK signature summary. */
public interface McpSignatureInfo {
    File apk();

    /** Numeric engine status code (0 verified, 1 invalid, 2 not signed, 3 unknown). */
    int statusCode();

    /** Status name: {@code verified}, {@code invalid}, {@code not_signed} or {@code unknown}. */
    String status();

    String statusLabel();

    boolean isVerified();

    boolean isSigned();

    String schemes();

    List<String> errors();

    List<McpCertificateInfo> certificates();
}
