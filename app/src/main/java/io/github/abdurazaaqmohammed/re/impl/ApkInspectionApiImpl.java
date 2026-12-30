package io.github.abdurazaaqmohammed.re.impl;

import io.github.abdurazaaqmohammed.re.api.ApkInspectionApi;
import io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector;
import io.github.abdurazaaqmohammed.domain.apk.ApkSignatureInfo;
import io.github.abdurazaaqmohammed.re.apk.SecurityScanReport;
import io.github.abdurazaaqmohammed.utils.CertUtil;

import androidx.annotation.Nullable;

import java.io.File;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;

/**
 * Adapter over ApkSignatureInfo, ApkProtectionDetector, SecurityScanReport,
 * and ApkSignatureTools. See ApkInspectionApi.
 *
 * <p>The constructor mirrors the engine dialog helper. Pass the same host
 * slice, dialog helper, ui helper, and pane flag that ApkSignatureTools
 * received.
 */
public final class ApkInspectionApiImpl implements ApkInspectionApi {

    public ApkInspectionApiImpl() {
    }

    @Override
    public SignatureInfo analyzeSignature(File apk) {
        ApkSignatureInfo info = ApkSignatureInfo.analyze(apk);
        X509Certificate primary = info.getPrimaryCertificate();
        return new SignatureInfo(info.getStatus(), info.getSchemes(),
                sha256Of(primary), subjectOf(primary));
    }

    @Override
    public List<String> detectProtections(File apk) {
        ApkProtectionDetector.Result result = ApkProtectionDetector.detect(apk);
        if (result == null || result.protections == null) {
            return List.of();
        }
        return List.copyOf(result.protections);
    }

    @Override
    public SecurityScan buildSecurityScan(int signatureStatus, int signerRelation,
                                          @Nullable List<String> protections,
                                          int highRiskPermissions, int mediumRiskPermissions,
                                          boolean debugCert, boolean v1Only) {
        SecurityScanReport report = SecurityScanReport.build(signatureStatus, signerRelation,
                protections, highRiskPermissions, mediumRiskPermissions, debugCert, v1Only);
        List<ScanReason> reasons = new ArrayList<>();
        if (report.reasons != null) {
            for (SecurityScanReport.Reason reason : report.reasons) {
                reasons.add(new ScanReason(ReasonCode.valueOf(reason.code.name()),
                        reason.count, reason.names));
            }
        }
        return new SecurityScan(Level.valueOf(report.level.name()), report.score, reasons);
    }

    /** SHA-256 digest of one certificate. Returns null without a certificate. */
    @Nullable
    private static String sha256Of(@Nullable X509Certificate cert) {
        if (cert == null) return null;
        try {
            return CertUtil.getSha256(cert);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Subject distinguished name of one certificate. Returns null without a
     * certificate. Apply display truncation in the caller.
     */
    @Nullable
    private static String subjectOf(@Nullable X509Certificate cert) {
        if (cert == null) return null;
        try {
            return CertUtil.formatPrincipal(cert.getSubjectX500Principal());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
