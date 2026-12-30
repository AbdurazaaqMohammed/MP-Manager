package io.github.abdurazaaqmohammed.re.apk;

import io.github.abdurazaaqmohammed.domain.apk.ApkSignatureInfo;
import io.github.abdurazaaqmohammed.domain.apk.ApkSignerRelation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pre-install risk report for a single APK, built from signals the codebase
 * already computes: signature status (ApkSignatureInfo), signer relation to
 * the installed app (ApkInstallAnalysis), packer/protection detection
 * (ApkProtectionDetector), permission risk counts (ApkPermissionAnalyzer),
 * whether the signer is the well-known Android debug key, and whether only
 * the legacy v1 signature scheme is present.
 *
 * <p>Pure data in, pure data out: no Android types, no I/O, fully
 * JVM-testable. The score is deliberately simple and explainable - every
 * point comes from one rule listed in {@link #reasons}, so the dialog can
 * show why a rating was given instead of a bare number. Reasons are
 * structured ({@link ReasonCode} plus count/names) rather than ready-made
 * sentences: this engine must not emit hardcoded English, the dialog
 * localizes each reason via string resources.
 *
 * <p>Level rules:
 * <ul>
 *   <li>HIGH needs both a score of at least {@link #SCORE_HIGH} and a signer
 *       component (unsigned, invalid signature, different signer, or a debug
 *       certificate). Packer detection and permissions alone can therefore
 *       reach at most MEDIUM, however suspicious the combination looks.</li>
 *   <li>A verified signature from the same signer as the installed app caps
 *       the level at MEDIUM regardless of score: a trusted app's own update
 *       must never be flagged HIGH merely for being packed or requesting
 *       SDK-sensitive permissions.</li>
 * </ul>
 */
public final class SecurityScanReport {

    public enum Level { LOW, MEDIUM, HIGH }

    /** Machine-readable reason codes; the dialog maps each to a localized string. */
    public enum ReasonCode {
        UNSIGNED,
        INVALID_SIGNATURE,
        UNVERIFIED_SIGNATURE,
        DIFFERENT_SIGNER,
        DEBUG_CERT,
        V1_ONLY,
        PACKER,
        HIGH_PERMISSIONS,
        MEDIUM_PERMISSIONS
    }

    /**
     * One scored finding. {@code count} carries the number of requested
     * permissions for {@link ReasonCode#HIGH_PERMISSIONS} /
     * {@link ReasonCode#MEDIUM_PERMISSIONS} (and the number of names for
     * {@link ReasonCode#PACKER}); {@code names} carries the detected
     * protection names for PACKER and is empty otherwise.
     */
    public static final class Reason {
        public final ReasonCode code;
        public final int count;
        public final List<String> names;

        public Reason(ReasonCode code, int count, List<String> names) {
            this.code = code;
            this.count = count;
            this.names = names == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(names));
        }

        public Reason(ReasonCode code) {
            this(code, 0, null);
        }
    }

    public static final int SCORE_HIGH = 50;
    public static final int SCORE_MEDIUM = 20;

    public static final int PENALTY_NOT_SIGNED = 50;
    public static final int PENALTY_INVALID_SIGNATURE = 55;
    public static final int PENALTY_UNKNOWN_SIGNATURE = 10;
    public static final int PENALTY_DIFFERENT_SIGNER = 30;
    public static final int PENALTY_DEBUG_CERT = 20;
    public static final int PENALTY_V1_ONLY = 10;
    public static final int PENALTY_PROTECTED = 20;
    public static final int PENALTY_PER_HIGH_PERMISSION = 10;
    public static final int PENALTY_PER_MEDIUM_PERMISSION = 3;
    public static final int CAP_HIGH_PERMISSIONS = 30;
    public static final int CAP_MEDIUM_PERMISSIONS = 9;

    public final Level level;
    public final int score;
    public final List<Reason> reasons;

    private SecurityScanReport(Level level, int score, List<Reason> reasons) {
        this.level = level;
        this.score = score;
        this.reasons = Collections.unmodifiableList(reasons);
    }

    public static SecurityScanReport build(int signatureStatus, int signerRelation,
                                           List<String> protections,
                                           int highRiskPermissions,
                                           int mediumRiskPermissions,
                                           boolean debugCert,
                                           boolean v1Only) {
        int score = 0;
        List<Reason> reasons = new ArrayList<>();
        // HIGH additionally requires one of these signer components to be present.
        boolean signerComponent = false;

        if (signatureStatus == ApkSignatureInfo.STATUS_NOT_SIGNED) {
            score += PENALTY_NOT_SIGNED;
            reasons.add(new Reason(ReasonCode.UNSIGNED));
            signerComponent = true;
        } else if (signatureStatus == ApkSignatureInfo.STATUS_INVALID) {
            score += PENALTY_INVALID_SIGNATURE;
            reasons.add(new Reason(ReasonCode.INVALID_SIGNATURE));
            signerComponent = true;
        } else if (signatureStatus == ApkSignatureInfo.STATUS_UNKNOWN) {
            score += PENALTY_UNKNOWN_SIGNATURE;
            reasons.add(new Reason(ReasonCode.UNVERIFIED_SIGNATURE));
        } else if (signatureStatus != ApkSignatureInfo.STATUS_VERIFIED) {
            // Unrecognized status int: treat as unverified rather than clean,
            // but it is not by itself a signer component.
            score += PENALTY_UNKNOWN_SIGNATURE;
            reasons.add(new Reason(ReasonCode.UNVERIFIED_SIGNATURE));
        }

        if (signerRelation == ApkSignerRelation.SIGNER_DIFFERENT) {
            score += PENALTY_DIFFERENT_SIGNER;
            reasons.add(new Reason(ReasonCode.DIFFERENT_SIGNER));
            signerComponent = true;
        }

        if (debugCert) {
            score += PENALTY_DEBUG_CERT;
            reasons.add(new Reason(ReasonCode.DEBUG_CERT));
            signerComponent = true;
        }

        if (v1Only) {
            score += PENALTY_V1_ONLY;
            reasons.add(new Reason(ReasonCode.V1_ONLY));
        }

        if (protections != null && !protections.isEmpty()) {
            score += PENALTY_PROTECTED;
            reasons.add(new Reason(ReasonCode.PACKER, protections.size(), protections));
        }

        if (highRiskPermissions > 0) {
            score += Math.min(highRiskPermissions * PENALTY_PER_HIGH_PERMISSION,
                    CAP_HIGH_PERMISSIONS);
            reasons.add(new Reason(ReasonCode.HIGH_PERMISSIONS, highRiskPermissions, null));
        }
        if (mediumRiskPermissions > 0) {
            score += Math.min(mediumRiskPermissions * PENALTY_PER_MEDIUM_PERMISSION,
                    CAP_MEDIUM_PERMISSIONS);
            reasons.add(new Reason(ReasonCode.MEDIUM_PERMISSIONS, mediumRiskPermissions, null));
        }

        Level level;
        if (score >= SCORE_HIGH && signerComponent) {
            level = Level.HIGH;
        } else if (score >= SCORE_MEDIUM) {
            level = Level.MEDIUM;
        } else {
            level = Level.LOW;
        }
        // A trusted app's own verified update must never go HIGH on
        // packer/permission points alone (see class javadoc).
        if (level == Level.HIGH
                && signatureStatus == ApkSignatureInfo.STATUS_VERIFIED
                && signerRelation == ApkSignerRelation.SIGNER_SAME) {
            level = Level.MEDIUM;
        }
        return new SecurityScanReport(level, score, reasons);
    }

    /**
     * Same inputs with the two boolean signals grouped with the signer inputs,
     * for callers that already have them next to the signature status.
     */
    public static SecurityScanReport build(int signatureStatus, int signerRelation,
                                           boolean debugCert, boolean v1Only,
                                           List<String> protections,
                                           int highRiskPermissions,
                                           int mediumRiskPermissions) {
        return build(signatureStatus, signerRelation, protections,
                highRiskPermissions, mediumRiskPermissions, debugCert, v1Only);
    }

    /** Legacy entry point: no debug-certificate / v1-only signals available. */
    public static SecurityScanReport build(int signatureStatus, int signerRelation,
                                           List<String> protections,
                                           int highRiskPermissions,
                                           int mediumRiskPermissions) {
        return build(signatureStatus, signerRelation, protections,
                highRiskPermissions, mediumRiskPermissions, false, false);
    }
}
