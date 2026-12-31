package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdurazaaqmohammed.ui.apk.ApkInstallAnalysis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class SecurityScanReportTest {

    private static final int OK_SIG = io.github.abdurazaaqmohammed.domain.apk.ApkSignatureInfo.STATUS_VERIFIED;
    private static final int NO_SIG = io.github.abdurazaaqmohammed.domain.apk.ApkSignatureInfo.STATUS_NOT_SIGNED;
    private static final int BAD_SIG = io.github.abdurazaaqmohammed.domain.apk.ApkSignatureInfo.STATUS_INVALID;
    private static final int UNKNOWN_SIG = io.github.abdurazaaqmohammed.domain.apk.ApkSignatureInfo.STATUS_UNKNOWN;
    private static final int SAME_SIGNER = ApkInstallAnalysis.SIGNER_SAME;
    private static final int OTHER_SIGNER = ApkInstallAnalysis.SIGNER_DIFFERENT;
    private static final int UNKNOWN_SIGNER = ApkInstallAnalysis.SIGNER_UNKNOWN;
    private static final List<String> NO_PROTECTION = Collections.emptyList();

    private static List<io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode> codes(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r) {
        List<io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode> out = new ArrayList<>();
        for (io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Reason reason : r.reasons) out.add(reason.code);
        return out;
    }

    @Test
    public void cleanApkStaysLow() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.LOW, r.level);
        assertEquals(0, r.score);
        assertTrue(r.reasons.isEmpty());
    }

    @Test
    public void unsignedApkIsHigh() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                NO_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH, r.level);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_NOT_SIGNED, r.score);
        assertEquals(Collections.singletonList(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.UNSIGNED),
                codes(r));
    }

    @Test
    public void invalidSignatureOutweighsUnsigned() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                BAD_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH, r.level);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_INVALID_SIGNATURE, r.score);
        assertEquals(Collections.singletonList(
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.INVALID_SIGNATURE), codes(r));
    }

    @Test
    public void unverifiableSignatureAloneStaysLow() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                UNKNOWN_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.LOW, r.level);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_UNKNOWN_SIGNATURE, r.score);
        assertEquals(Collections.singletonList(
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.UNVERIFIED_SIGNATURE), codes(r));
    }

    @Test
    public void differentSignerAloneStaysMedium() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, OTHER_SIGNER, NO_PROTECTION, 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, r.level);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_DIFFERENT_SIGNER, r.score);
        assertEquals(Collections.singletonList(
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.DIFFERENT_SIGNER), codes(r));
    }

    @Test
    public void differentSignerWithUnsignedApkIsHigh() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                NO_SIG, OTHER_SIGNER, NO_PROTECTION, 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH, r.level);
    }

    @Test
    public void protectionAddsReason() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER,
                Collections.singletonList("360 jiagu"), 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, r.level);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_PROTECTED, r.score);
        assertEquals(Collections.singletonList(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.PACKER),
                codes(r));
        assertEquals(Collections.singletonList("360 jiagu"), r.reasons.get(0).names);
        assertEquals(1, r.reasons.get(0).count);
    }

    @Test
    public void highPermissionsCapApplies() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport capped = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 5, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.CAP_HIGH_PERMISSIONS, capped.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, capped.level);

        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport belowCap = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 2, 0, false, false);
        assertEquals(2 * io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_PER_HIGH_PERMISSION,
                belowCap.score);
    }

    @Test
    public void mediumPermissionsCapApplies() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport capped = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 0, 7, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.CAP_MEDIUM_PERMISSIONS, capped.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.LOW, capped.level);
    }

    @Test
    public void permissionReasonsCarryCounts() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport one = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 1, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.HIGH_PERMISSIONS, one.reasons.get(0).code);
        assertEquals(1, one.reasons.get(0).count);
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport many = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 3, 1, false, false);
        assertEquals(3, many.reasons.get(0).count);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.MEDIUM_PERMISSIONS,
                many.reasons.get(1).code);
        assertEquals(1, many.reasons.get(1).count);
    }

    @Test
    public void reasonsFollowSignatureSignerProtectionPermissionOrder() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                NO_SIG, OTHER_SIGNER, Arrays.asList("packer"), 2, 1, true, true);
        assertEquals(Arrays.asList(
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.UNSIGNED,
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.DIFFERENT_SIGNER,
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.DEBUG_CERT,
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.V1_ONLY,
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.PACKER,
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.HIGH_PERMISSIONS,
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.MEDIUM_PERMISSIONS), codes(r));
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_NOT_SIGNED
                        + io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_DIFFERENT_SIGNER
                        + io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_DEBUG_CERT
                        + io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_V1_ONLY
                        + io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_PROTECTED
                        + 2 * io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_PER_HIGH_PERMISSION
                        + io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_PER_MEDIUM_PERMISSION,
                r.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH, r.level);
    }

    @Test
    public void nullProtectionListTreatedAsNone() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, null, 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.LOW, r.level);
        assertEquals(0, r.score);
        assertTrue(r.reasons.isEmpty());
    }

    @Test
    public void packerReasonCarriesAllNames() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER,
                Arrays.asList("jiagu", "dexguard", "bangcle"), 0, 0, false, false);
        assertEquals(1, r.reasons.size());
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.PACKER, r.reasons.get(0).code);
        assertEquals(Arrays.asList("jiagu", "dexguard", "bangcle"), r.reasons.get(0).names);
        assertEquals(3, r.reasons.get(0).count);
    }

    @Test
    public void scoreBoundariesMatchLevelThresholds() {
        // 50 (unsigned) is exactly the HIGH threshold, and is a signer component.
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                NO_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.SCORE_HIGH, r.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH, r.level);
        // 20 (protection) is exactly the MEDIUM threshold.
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport boundary = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, Collections.singletonList("packer"), 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.SCORE_MEDIUM, boundary.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, boundary.level);
    }

    @Test
    public void sameSignerVerifiedPackerPlusHighPermissionsStaysMedium() {
        // 20 (packer) + 30 (3 high perms, capped) = 50, but a verified
        // same-signer update caps at MEDIUM regardless of score.
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER,
                Collections.singletonList("packer"), 3, 0, false, false);
        assertEquals(50, r.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, r.level);
    }

    @Test
    public void packerPlusPermissionsWithoutSignerIssueStaysMedium() {
        // 20 + 30 + 9 = 59 with no signer component (fresh install, signer
        // unknown): HIGH additionally requires a signer component.
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, UNKNOWN_SIGNER,
                Collections.singletonList("packer"), 3, 3, false, false);
        assertEquals(59, r.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, r.level);
    }

    @Test
    public void differentSignerPlusPermissionsReachesHigh() {
        // 30 (different signer) + 20 (2 high perms) = 50 with a signer component.
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, OTHER_SIGNER, NO_PROTECTION, 2, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.SCORE_HIGH, r.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH, r.level);
    }

    @Test
    public void unsignedPlusPermissionsIsHigh() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                NO_SIG, UNKNOWN_SIGNER, NO_PROTECTION, 1, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_NOT_SIGNED
                + io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_PER_HIGH_PERMISSION, r.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH, r.level);
        assertEquals(Arrays.asList(
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.UNSIGNED,
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.HIGH_PERMISSIONS), codes(r));
    }

    @Test
    public void debugCertAloneStaysMedium() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, UNKNOWN_SIGNER, NO_PROTECTION, 0, 0, true, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_DEBUG_CERT, r.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, r.level);
        assertEquals(Collections.singletonList(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.DEBUG_CERT),
                codes(r));
    }

    @Test
    public void debugCertPlusDifferentSignerIsHigh() {
        // 20 (debug cert, a signer component) + 30 (different signer) = 50.
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, OTHER_SIGNER, NO_PROTECTION, 0, 0, true, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.SCORE_HIGH, r.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH, r.level);
    }

    @Test
    public void debugCertAndV1OnlyWeightsApplyWithoutReachingHigh() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, UNKNOWN_SIGNER, NO_PROTECTION, 0, 0, true, true);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_DEBUG_CERT
                + io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_V1_ONLY, r.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, r.level);
    }

    @Test
    public void v1OnlyAloneStaysLow() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0, false, true);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_V1_ONLY, r.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.LOW, r.level);
        assertEquals(Collections.singletonList(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.V1_ONLY),
                codes(r));
    }

    @Test
    public void unknownStatusIntIsUnverifiedAndNotASignerComponent() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport alone = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                999, SAME_SIGNER, NO_PROTECTION, 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_UNKNOWN_SIGNATURE, alone.score);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.LOW, alone.level);
        assertEquals(Collections.singletonList(
                io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.UNVERIFIED_SIGNATURE), codes(alone));

        // Even a score past the HIGH threshold stays MEDIUM: an unrecognized
        // status is unverified, not a signer component.
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport loaded = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                999, UNKNOWN_SIGNER,
                Collections.singletonList("packer"), 3, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, loaded.level);
    }

    @Test
    public void freshInstallUnknownSignerCleanStaysLow() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, UNKNOWN_SIGNER, NO_PROTECTION, 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.LOW, r.level);
        assertEquals(0, r.score);
        assertTrue(r.reasons.isEmpty());
    }

    @Test
    public void freshInstallUnknownSignerPackerStaysMedium() {
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport r = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                OK_SIG, UNKNOWN_SIGNER,
                Collections.singletonList("packer"), 0, 0, false, false);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, r.level);
        assertEquals(io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.PENALTY_PROTECTED, r.score);
    }
}
