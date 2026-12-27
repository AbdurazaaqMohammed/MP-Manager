package io.github.abdurazaaqmohammed.domain.mcp.tools;

/** Pure value certificate details for an APK signature report. */
public interface McpCertificateInfo {
    String subject();

    String issuer();

    String sha256();

    String sha1();

    String md5();

    String notBefore();

    String notAfter();
}
