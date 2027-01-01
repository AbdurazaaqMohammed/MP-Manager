package io.github.abdurazaaqmohammed.domain.apk.extract;

/**
 * Pure comparison result between a candidate APK on disk and the installed
 * copy of its package. Relation and signature status integer values match
 * the pre-install engine codes; UI formats summary/detail strings locally.
 */
public final class ApkInstallComparison {

    public static final int VERSION_NEWER = 0;
    public static final int VERSION_OLDER = 1;
    public static final int VERSION_SAME = 2;
    public static final int VERSION_DIFFERENT = 3;

    public static final int SIGNER_SAME = 0;
    public static final int SIGNER_DIFFERENT = 1;
    public static final int SIGNER_UNKNOWN = 2;

    public static final int SIG_STATUS_VERIFIED = 0;
    public static final int SIG_STATUS_INVALID = 1;
    public static final int SIG_STATUS_NOT_SIGNED = 2;
    public static final int SIG_STATUS_UNKNOWN = 3;

    public final boolean installed;
    public final String packageName;
    public final String versionName;
    public final long versionCode;
    public final String installedVersionName;
    public final long installedVersionCode;
    public final int versionRelation;
    public final int signerRelation;
    public final boolean sameBytes;
    public final String checksum;
    public final String installedChecksum;
    public final String signerSubject;
    public final String installedSignerSubject;
    public final String signerCertSha256;
    public final String installedSignerCertSha256;
    public final int candidateSignatureStatus;
    public final SecurityScanInfo securityScan;

    public ApkInstallComparison(boolean installed, String packageName, String versionName,
                                long versionCode, String installedVersionName, long installedVersionCode,
                                int versionRelation, int signerRelation, boolean sameBytes,
                                String checksum, String installedChecksum, String signerSubject,
                                String installedSignerSubject, String signerCertSha256,
                                String installedSignerCertSha256, int candidateSignatureStatus,
                                SecurityScanInfo securityScan) {
        this.installed = installed;
        this.packageName = packageName;
        this.versionName = versionName;
        this.versionCode = versionCode;
        this.installedVersionName = installedVersionName;
        this.installedVersionCode = installedVersionCode;
        this.versionRelation = versionRelation;
        this.signerRelation = signerRelation;
        this.sameBytes = sameBytes;
        this.checksum = checksum;
        this.installedChecksum = installedChecksum;
        this.signerSubject = signerSubject;
        this.installedSignerSubject = installedSignerSubject;
        this.signerCertSha256 = signerCertSha256;
        this.installedSignerCertSha256 = installedSignerCertSha256;
        this.candidateSignatureStatus = candidateSignatureStatus;
        this.securityScan = securityScan;
    }

    public boolean isDifferentSigner() {
        return signerRelation == SIGNER_DIFFERENT;
    }

    public boolean isDowngrade() {
        return versionRelation == VERSION_OLDER;
    }

    public boolean isIdentical() {
        return sameBytes && signerRelation == SIGNER_SAME;
    }

    public boolean isSuspicious() {
        return installed && signerRelation == SIGNER_DIFFERENT;
    }

    public boolean needsUninstallFirst() {
        return installed && (isDifferentSigner() || isDowngrade());
    }

    public boolean isHighRiskScan() {
        return securityScan != null && securityScan.level == SecurityRiskLevel.HIGH;
    }

    public SignatureVerifyStatus signatureVerifyStatus() {
        switch (candidateSignatureStatus) {
            case SIG_STATUS_VERIFIED:
                return SignatureVerifyStatus.VERIFIED;
            case SIG_STATUS_INVALID:
                return SignatureVerifyStatus.INVALID;
            case SIG_STATUS_NOT_SIGNED:
                return SignatureVerifyStatus.NOT_SIGNED;
            default:
                return SignatureVerifyStatus.UNKNOWN;
        }
    }
}
