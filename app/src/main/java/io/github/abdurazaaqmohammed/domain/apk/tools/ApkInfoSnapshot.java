package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * Immutable snapshot of APK-derived rows safe to cache.
 */
public record ApkInfoSnapshot(
        String packageName,
        String label,
        String versionName,
        long versionCode,
        int targetSdk,
        int minSdk,
        int entryCount,
        String signatureLabel,
        String certSha256,
        boolean signatureAnalyzed,
        boolean protectedApk,
        String protectionSummary,
        boolean protectionAnalyzed,
        boolean hasIl2Cpp,
        boolean hasNativeLibs,
        boolean isFlutter,
        boolean nativeAnalyzed,
        boolean complete,
        long storedAt) {
    public ApkInfoSnapshot {
        packageName = packageName == null ? "" : packageName;
        label = label == null ? "" : label;
        versionName = versionName == null ? "" : versionName;
        signatureLabel = signatureLabel == null ? "" : signatureLabel;
        certSha256 = certSha256 == null ? "" : certSha256;
    }

}
