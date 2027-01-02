package io.github.abdurazaaqmohammed.domain.apk.extract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.extract.ApkInstallComparison;
import io.github.abdu.domain.apk.extract.SecurityRiskLevel;
import io.github.abdu.domain.apk.extract.SecurityScanInfo;
import io.github.abdu.domain.apk.extract.SignatureVerifyStatus;

public class ApkInstallComparisonTest {

    private static ApkInstallComparison build(int versionRelation, int signerRelation,
            int sigStatus, SecurityScanInfo scan) {
        return new ApkInstallComparison(true, "com.example", "1.1", 11, "1.0", 10,
                versionRelation, signerRelation, false, "cs", "is",
                "CN=a", "CN=b", "sha-a", "sha-b", sigStatus, scan);
    }

    @Test
    public void downgrade_and_signer_predicates() {
        ApkInstallComparison c = build(ApkInstallComparison.VERSION_OLDER,
                ApkInstallComparison.SIGNER_DIFFERENT,
                ApkInstallComparison.SIG_STATUS_VERIFIED, null);
        assertTrue(c.isDifferentSigner());
        assertTrue(c.isDowngrade());
        assertTrue(c.needsUninstallFirst());
        assertFalse(c.isHighRiskScan());
        assertEquals(SignatureVerifyStatus.VERIFIED, c.signatureVerifyStatus());
        ApkInstallComparison clean = build(ApkInstallComparison.VERSION_SAME,
                ApkInstallComparison.SIGNER_SAME,
                ApkInstallComparison.SIG_STATUS_NOT_SIGNED, null);
        assertFalse(clean.needsUninstallFirst());
        assertEquals(SignatureVerifyStatus.NOT_SIGNED, clean.signatureVerifyStatus());
    }

    @Test
    public void signature_status_mapping_and_high_risk_scan() {
        assertEquals(SignatureVerifyStatus.INVALID,
                build(0, 0, ApkInstallComparison.SIG_STATUS_INVALID, null).signatureVerifyStatus());
        assertEquals(SignatureVerifyStatus.UNKNOWN,
                build(0, 0, 99, null).signatureVerifyStatus());
        SecurityScanInfo high = new SecurityScanInfo(SecurityRiskLevel.HIGH, 9, null);
        assertTrue(build(0, 0, 0, high).isHighRiskScan());
        assertFalse(build(0, 0, 0,
                new SecurityScanInfo(SecurityRiskLevel.LOW, 1, null)).isHighRiskScan());
    }
}