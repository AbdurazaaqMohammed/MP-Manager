package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.File;
import java.util.List;

/**
 * Port bridging APK signature, protection, pre-install comparison/security
 * scan, and APK signing engines. Returns pure domain DTOs and codes; UI maps
 * reason codes and relations to localized strings.
 */
public interface ApkInstallAnalysisPort {

    /** Info-mode values controlling pre-install comparison sheet display. */
    public static final String INFO_MODE_NEVER = "never";
    public static final String INFO_MODE_WHEN_SIGNATURE_DIFFERS = "when_differs";
    public static final String INFO_MODE_ALWAYS = "always";

    ApkInstallComparison analyzeInstallCandidate(File apk);

    /**
     * Analyzes {@code apk} against the installed copy. When {@code explicitSplits}
     * is non-null the security scan aggregates over {@code apk} plus those exact
     * split files; null falls back to same-package sibling APKs.
     */
    ApkInstallComparison analyzeInstallCandidate(File apk, List<File> explicitSplits);

    /** Signer certificate SHA-256 hex fingerprints for each archive (null entry on failure). */
    List<String> signerFingerprints(List<File> apks);

    /** Cached signature status label for an APK ("Unknown" when unavailable). */
    String resolveSignatureLabel(File apk);

    SignatureVerifyStatus getSignatureStatus(File apk);

    /** Protection/packer detection on an APK file or a directory of split APKs. */
    ProtectionInfo checkProtection(File target);

    /** SHA-256 hex string of a file, or empty string on error. */
    String sha256Hex(File file);

    String getInstallInfoMode();

    void setInstallInfoMode(String mode);

    /** True when the pre-install comparison sheet should be shown for this candidate. */
    boolean shouldShowInstallInfo(ApkInstallComparison analysis);

    /** True when root/shizuku silent install can currently apply a downgrade. */
    boolean isPrivilegedDowngradeReady();

    /** Saved key/signing preferences resolved without prompting UI. */
    ApkSigningConfig loadSavedSigningConfig();

    /** Returns a password variant that unlocks the key file, or null when none does. */
    String resolveVerifiedPassword(String keyPath, String password);

    boolean requiresPassword(String keyPath);

    /**
     * Signs APK files in place using the explicit key configuration. Throws on
     * failure or cancellation (cancellation is reported via unchecked
     * cancellation exceptions or {@link java.io.InterruptedIOException}). Runs
     * on a worker thread.
     */
    void signApkFiles(List<File> files, ApkSigningConfig config, OperationProgress progress) throws Exception;

    default void signApkFile(File file, ApkSigningConfig config) throws Exception {
        signApkFiles(java.util.Collections.singletonList(file), config, null);
    }
}
