package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.util.List;

import androidx.annotation.Nullable;

/**
 * Operation-level API over the APK signature inspection engine.
 *
 * <p>Screen code obtains one instance from {@link ReGateway} and calls these
 * methods instead of the engine classes. The engine stays inside the re
 * domain. Signatures expose plain data only: files, strings, numbers, and
 * the result types defined here.
 *
 * <p>The signature status codes mirror the engine codes. Keep the values
 * stable, because callers store and compare them as ints.
 */
public interface ApkInspectionApi {

    /** Signature status: the APK verifies under every declared scheme. */
    int STATUS_VERIFIED = 0;

    /** Signature status: verification failed. */
    int STATUS_INVALID = 1;

    /** Signature status: the APK carries no signature. */
    int STATUS_NOT_SIGNED = 2;

    /** Signature status: verification gave no answer. */
    int STATUS_UNKNOWN = 3;

    /** Inspects the signing schemes and primary certificate of an APK. */
    SignatureInfo analyzeSignature(File apk);

    /** Returns protection names detected on the given APK (never null). */
    List<String> detectProtections(File apk);

    /** Builds a scored install-risk verdict from plain inputs. */
    SecurityScan buildSecurityScan(int signatureStatus, int signerRelation,
                                   @Nullable List<String> protections,
                                   int highRiskPermissions, int mediumRiskPermissions,
                                   boolean debugCert, boolean v1Only);

    /** Signature verification result of one APK. */
    final class SignatureInfo {
        /** One of STATUS_VERIFIED, STATUS_INVALID, STATUS_NOT_SIGNED, STATUS_UNKNOWN. */
        public final int status;
        /** Comma-separated scheme list, for example "V1, V2, V3". */
        @Nullable
        public final String schemes;
        /** SHA-256 digest of the primary signer certificate. Null without a certificate. */
        @Nullable
        public final String primaryCertSha256;
        /** Subject distinguished name of the primary signer certificate. Null without a certificate. */
        @Nullable
        public final String primaryCertSubject;

        public SignatureInfo(int status, @Nullable String schemes,
                             @Nullable String primaryCertSha256,
                             @Nullable String primaryCertSubject) {
            this.status = status;
            this.schemes = schemes;
            this.primaryCertSha256 = primaryCertSha256;
            this.primaryCertSubject = primaryCertSubject;
        }
    }

    /** Scored install-risk verdict of one install candidate. */
    final class SecurityScan {
        /** Risk level of the scan. */
        public final Level level;
        /** Numeric score of the scan. */
        public final int score;
        /** Scored findings in engine order. */
        public final List<ScanReason> reasons;

        public SecurityScan(Level level, int score, List<ScanReason> reasons) {
            this.level = level;
            this.score = score;
            this.reasons = reasons;
        }
    }

    /** Risk level of a security scan. */
    enum Level { LOW, MEDIUM, HIGH }

    /** One scored finding of a security scan. */
    final class ScanReason {
        /** Machine-readable code of the finding. */
        public final ReasonCode code;
        /**
         * Number of requested permissions for HIGH_PERMISSIONS and
         * MEDIUM_PERMISSIONS, and the number of names for PACKER. Zero
         * otherwise.
         */
        public final int count;
        /** Protection names for PACKER. Null otherwise. */
        @Nullable
        public final List<String> names;

        public ScanReason(ReasonCode code, int count, @Nullable List<String> names) {
            this.code = code;
            this.count = count;
            this.names = names;
        }
    }

    /** Machine-readable reason codes; the dialog maps each to a string. */
    enum ReasonCode {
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
}
