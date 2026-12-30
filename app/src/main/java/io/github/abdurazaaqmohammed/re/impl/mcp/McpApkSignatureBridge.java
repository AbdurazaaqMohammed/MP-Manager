package io.github.abdurazaaqmohammed.re.impl.mcp;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.mcp.tools.McpApkSignaturePort;
import io.github.abdurazaaqmohammed.domain.mcp.tools.McpCertificateInfo;
import io.github.abdurazaaqmohammed.domain.mcp.tools.McpSignatureInfo;
import io.github.abdurazaaqmohammed.domain.apk.ApkSignatureInfo;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;

/** Gateway bridge exposing APK signature inspection to MCP domain callers. */
public final class McpApkSignatureBridge implements McpApkSignaturePort {

    public McpApkSignatureBridge() {
    }

    @Override
    public McpSignatureInfo inspectSignature(File apk) {
        ApkSignatureInfo sig = ApkSignatureInfo.analyze(apk);
        if (sig == null) return null;
        return new SignatureInfoView(sig);
    }

    @Override
    public String describeSignature(File apk) {
        try {
            ApkSignatureInfo sig = ApkSignatureInfo.analyze(apk);
            if (sig == null || sig.getStatus() == ApkSignatureInfo.STATUS_NOT_SIGNED) {
                return sig == null ? "unknown" : "not signed";
            }
            String schemes = sig.getSchemes();
            int count = sig.getCertificates().size();
            return "schemes=" + schemes + ", certificates=" + count;
        } catch (Throwable t) {
            return "unknown";
        }
    }

    @Override
    public boolean isSigned(File apk) {
        if (apk == null) return false;
        ApkSignatureInfo sig = ApkSignatureInfo.analyze(apk);
        return sig != null && sig.getStatus() != ApkSignatureInfo.STATUS_NOT_SIGNED;
    }

    @Override
    public boolean hasV1Signature(File apk) {
        return apk != null && ApkSignatureInfo.hasV1Signature(apk);
    }

    @Override
    public boolean hasSignatureMaterial(File apk) {
        return apk != null && ApkSignatureInfo.hasSignatureMaterial(apk);
    }

    private static String statusName(int status) {
        if (status == ApkSignatureInfo.STATUS_VERIFIED) return "verified";
        if (status == ApkSignatureInfo.STATUS_INVALID) return "invalid";
        if (status == ApkSignatureInfo.STATUS_NOT_SIGNED) return "not_signed";
        return "unknown";
    }

    private static final class SignatureInfoView implements McpSignatureInfo {
        private final ApkSignatureInfo engine;

        SignatureInfoView(ApkSignatureInfo engine) {
            this.engine = engine;
        }

        @Override
        public File apk() {
            return engine.getApk();
        }

        @Override
        public int statusCode() {
            return engine.getStatus();
        }

        @Override
        public String status() {
            return statusName(engine.getStatus());
        }

        @Override
        public String statusLabel() {
            return engine.getStatusLabel();
        }

        @Override
        public boolean isVerified() {
            return engine.isVerified();
        }

        @Override
        public boolean isSigned() {
            return engine.getStatus() != ApkSignatureInfo.STATUS_NOT_SIGNED;
        }

        @Override
        public String schemes() {
            return engine.getSchemes();
        }

        @Override
        public List<String> errors() {
            List<String> errs = engine.getErrors();
            return errs == null ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(errs));
        }

        @Override
        public List<McpCertificateInfo> certificates() {
            List<X509Certificate> certs = engine.getCertificates();
            List<McpCertificateInfo> out = new ArrayList<>();
            if (certs != null) {
                for (X509Certificate cert : certs) {
                    if (cert != null) out.add(new CertInfoView(cert));
                }
            }
            return Collections.unmodifiableList(out);
        }
    }

    private static final class CertInfoView implements McpCertificateInfo {
        private final String subject;
        private final String issuer;
        private final String sha256;
        private final String sha1;
        private final String md5;
        private final String notBefore;
        private final String notAfter;

        CertInfoView(X509Certificate cert) {
            this.subject = cert.getSubjectX500Principal() != null
                    ? cert.getSubjectX500Principal().getName() : "";
            this.issuer = cert.getIssuerX500Principal() != null
                    ? cert.getIssuerX500Principal().getName() : "";
            this.sha256 = digestOf(cert, "SHA-256");
            this.sha1 = digestOf(cert, "SHA-1");
            this.md5 = digestOf(cert, "MD5");
            this.notBefore = cert.getNotBefore() != null ? cert.getNotBefore().toString() : "";
            this.notAfter = cert.getNotAfter() != null ? cert.getNotAfter().toString() : "";
        }

        private static String digestOf(X509Certificate cert, String algorithm) {
            try {
                return HashUtil.hashStream(new ByteArrayInputStream(cert.getEncoded()), algorithm);
            } catch (Exception e) {
                return "";
            }
        }

        @Override
        public String subject() {
            return subject;
        }

        @Override
        public String issuer() {
            return issuer;
        }

        @Override
        public String sha256() {
            return sha256;
        }

        @Override
        public String sha1() {
            return sha1;
        }

        @Override
        public String md5() {
            return md5;
        }

        @Override
        public String notBefore() {
            return notBefore;
        }

        @Override
        public String notAfter() {
            return notAfter;
        }
    }
}
