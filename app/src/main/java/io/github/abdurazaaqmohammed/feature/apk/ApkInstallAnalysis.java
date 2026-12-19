package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.ApkInfoUtil;
import io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo;
import io.github.abdurazaaqmohammed.utils.CertUtil;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import androidx.annotation.Nullable;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;


/**
 * Compares an APK on disk with the version already installed on the device, the
 * way InstallerX Revived's "app info" does: is the candidate newer, older or the
 * same build; is it signed by the same key or by someone else; are the two
 * archives byte-for-byte the same; and does the signer's certificate look like
 * the same developer.
 *
 * <p>The interesting case for a file manager is not "will this install" (the
 * system answers that) but "is this actually the app I have, or has someone
 * swapped in a look-alike". A different signer on a downgrade is the classic
 * way to get code executed as a package you already trust.
 */
public final class ApkInstallAnalysis {

    public static final int VERSION_NEWER = 0;
    public static final int VERSION_OLDER = 1;
    public static final int VERSION_SAME = 2;
    public static final int VERSION_DIFFERENT = 3;

    public static final int SIGNER_SAME = 0;
    public static final int SIGNER_DIFFERENT = 1;
    public static final int SIGNER_UNKNOWN = 2;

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
    public final io.github.abdurazaaqmohammed.re.apk.SecurityScanReport securityScan;

    private ApkInstallAnalysis(boolean installed, String packageName, String versionName, long versionCode,
                              String installedVersionName, long installedVersionCode, int versionRelation,
                              int signerRelation, boolean sameBytes, String checksum, String installedChecksum,
                              String signerSubject, String installedSignerSubject,
                              String signerCertSha256, String installedSignerCertSha256,
                              int candidateSignatureStatus, io.github.abdurazaaqmohammed.re.apk.SecurityScanReport securityScan) {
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

    /** True when the two APKs are the same file with the same signer. */
    public boolean isIdentical() {
        return sameBytes && signerRelation == SIGNER_SAME;
    }

    /**
     * A same-named package signed by a different key cannot be an update; it is
     * either a repackaged app or an outright impostor.
     */
    public boolean isSuspicious() {
        return installed && signerRelation == SIGNER_DIFFERENT;
    }

    /** One-line summary for the APK info dialog's "Installed" row. */
    public String summary(Context context) {
        if (!installed) return context.getString(R.string.not_installed);
        StringBuilder sb = new StringBuilder();
        String installedLabel = describe(installedVersionName, installedVersionCode);
        switch (versionRelation) {
            case VERSION_NEWER:
                sb.append(context.getString(R.string.apk_compare_newer, installedLabel));
                break;
            case VERSION_OLDER:
                sb.append(context.getString(R.string.apk_compare_older, installedLabel));
                break;
            case VERSION_SAME:
                sb.append(context.getString(R.string.apk_compare_same, installedLabel));
                break;
            default:
                sb.append(installedLabel);
                break;
        }
        switch (signerRelation) {
            case SIGNER_SAME:
                sb.append(" · ").append(context.getString(R.string.apk_compare_same_signer));
                break;
            case SIGNER_DIFFERENT:
                sb.append(" · ").append(context.getString(R.string.apk_compare_other_signer));
                break;
            default:
                break;
        }
        if (sameBytes) sb.append(" · ").append(context.getString(R.string.apk_compare_same_file));
        return sb.toString();
    }

    /** Multi-line detail for the pre-install confirmation. */
    public String details(Context context) {
        StringBuilder sb = new StringBuilder();
        if (!installed) {
            sb.append(context.getString(R.string.apk_compare_new_install));
            if (!TextUtils_isEmpty(checksum)) {
                sb.append('\n').append(context.getString(R.string.apk_compare_sha256, shortHash(checksum)));
            }
            return sb.toString();
        }
        sb.append(summary(context));
        if (!TextUtils_isEmpty(installedChecksum) && !checksum.isEmpty()) {
            sb.append('\n').append(context.getString(R.string.apk_compare_sha256,
                    shortHash(installedChecksum) + " \u2192 " + shortHash(checksum)));
        }
        if (!TextUtils_isEmpty(signerSubject)) {
            sb.append('\n').append(context.getString(R.string.apk_compare_signer_subject, signerSubject));
        }
        if (!TextUtils_isEmpty(installedSignerSubject) && !installedSignerSubject.equals(signerSubject)) {
            sb.append('\n').append(context.getString(R.string.apk_compare_installed_signer, installedSignerSubject));
        }
        return sb.toString();
    }

    private static String describe(String versionName, long versionCode) {
        String name = TextUtils_isEmpty(versionName) ? "" : versionName;
        return name.isEmpty() ? String.valueOf(versionCode) : name + " (" + versionCode + ")";
    }

    public static ApkInstallAnalysis analyze(Context context, File apk) {
        return analyze(context, apk, null);
    }

    /**
     * Analyzes {@code apk} against the currently installed copy (if any).
     * When {@code explicitSplits} is non-null, the security scan aggregates
     * over {@code apk} plus those exact split files instead of scanning the
     * parent directory for same-package siblings. Callers must pass only
     * files that belong to this package; the list is filtered by file
     * existence only. An empty list means no siblings. A null list means
     * the legacy folder scan. Checksums stay empty when the install-info
     * mode hides the info sheet for this install.
     */
    public static ApkInstallAnalysis analyze(Context context, File apk, List<File> explicitSplits) {
        File effectiveApk = apk;
        final List<File> tempExtractedFiles = new ArrayList<>();
        // Every .apk materialized from a bundle archive, base included, so the
        // security scan aggregates protections/permissions over all splits.
        final List<File> bundleSplits = new ArrayList<>();
        if (apk != null && apk.exists()) {
            String name = apk.getName().toLowerCase(Locale.ROOT);
            boolean isArchive = name.endsWith(".apks") || name.endsWith(".xapk") || name.endsWith(".apkm") || name.endsWith(".aspk") || name.endsWith(".zip");
            if (isArchive) {
                try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(apk)) {
                    List<java.util.zip.ZipEntry> apkEntries = new ArrayList<>();
                    java.util.zip.ZipEntry baseEntry = null;
                    java.util.zip.ZipEntry firstApkEntry = null;
                    java.util.Enumeration<? extends java.util.zip.ZipEntry> entries = zf.entries();
                    while (entries.hasMoreElements()) {
                        java.util.zip.ZipEntry ze = entries.nextElement();
                        String en = ze.getName().toLowerCase(Locale.ROOT);
                        if (ze.isDirectory() || !en.endsWith(".apk")) continue;
                        apkEntries.add(ze);
                        if (firstApkEntry == null) firstApkEntry = ze;
                        if (baseEntry == null
                                && (en.equals("base.apk") || en.endsWith("/base.apk") || en.equals("base-master.apk") || en.endsWith("/base-master.apk") || en.equals("master.apk") || en.equals("main.apk") || en.equals("standalone.apk"))) {
                            baseEntry = ze;
                        }
                    }
                    if (baseEntry == null) baseEntry = firstApkEntry;
                    long stamp = System.currentTimeMillis();
                    int index = 0;
                    for (java.util.zip.ZipEntry ze : apkEntries) {
                        File extracted = new File(context.getCacheDir(),
                                "analysis_" + stamp + "_" + (index++) + ".apk");
                        try (InputStream is = zf.getInputStream(ze);
                             FileOutputStream fos = new FileOutputStream(extracted)) {
                            byte[] buf = new byte[65536];
                            int n;
                            while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                            tempExtractedFiles.add(extracted);
                            bundleSplits.add(extracted);
                            if (ze == baseEntry) effectiveApk = extracted;
                        } catch (Throwable ignored) {
                            // Fail open: a split that will not extract simply
                            // does not contribute to the aggregated scan.
                            if (extracted.exists() && !tempExtractedFiles.contains(extracted)) {
                                extracted.delete();
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        try {
            String pkg = null;
            String versionName = null;
            long versionCode = 0;
            PackageInfo archive = null;
            try {
                // GET_PERMISSIONS here lets the scan reuse this fetch for the
                // base APK instead of fetching its permissions a second time.
                archive = context.getPackageManager()
                        .getPackageArchiveInfo(effectiveApk.getAbsolutePath(),
                                PackageManager.GET_PERMISSIONS);
                if (archive != null) {
                    pkg = archive.packageName;
                    versionName = archive.versionName;
                    versionCode = ApkInfoUtil.getVersionCode(archive);
                }
            } catch (Throwable ignored) {
            }

            String infoMode = InstallerConfig.getInstallInfoMode(context);

            ApkSignatureInfo archiveSig = null;
            try {
                archiveSig = ApkSignatureInfo.analyze(effectiveApk);
            } catch (Throwable ignored) {
            }
            String archiveCert = archiveSig == null ? null : sha256(archiveSig.getPrimaryCertificate());
            String archiveSubject = archiveSig == null ? null : subjectOf(archiveSig.getPrimaryCertificate());

            int candidateSigStatus = archiveSig == null ? ApkSignatureInfo.STATUS_UNKNOWN : archiveSig.getStatus();
            boolean debugCert = isDebugCert(archiveSubject);
            boolean v1Only = isV1Only(archiveSig);

            // Aggregate the scan over every split in the bundle, not just the
            // base: bundle archives materialize all splits above; callers that
            // already hold the split list pass explicitSplits to avoid scanning
            // unrelated APKs in the parent directory. Only legacy single-arg
            // callers fall back to samePackageSiblings().
            Map<String, PackageInfo> fetchedByPath = new HashMap<>();
            if (archive != null && effectiveApk != null) {
                fetchedByPath.put(effectiveApk.getAbsolutePath(), archive);
            }
            List<File> splitFiles = new ArrayList<>();
            if (!bundleSplits.isEmpty()) {
                splitFiles.addAll(bundleSplits);
            } else if (explicitSplits != null) {
                Set<String> seenPaths = new HashSet<>();
                if (effectiveApk != null && seenPaths.add(effectiveApk.getAbsolutePath())) {
                    splitFiles.add(effectiveApk);
                }
                for (File split : explicitSplits) {
                    if (split != null && split.isFile() && seenPaths.add(split.getAbsolutePath())) {
                        splitFiles.add(split);
                    }
                }
            } else {
                if (effectiveApk != null) splitFiles.add(effectiveApk);
                splitFiles.addAll(samePackageSiblings(context, effectiveApk, pkg, fetchedByPath));
            }

            List<String> detectedProtections = collectProtections(splitFiles);
            int[] permRisk = permissionRiskCounts(context, splitFiles, effectiveApk, archive, fetchedByPath);
            io.github.abdurazaaqmohammed.re.apk.SecurityScanReport unsignedScan = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(candidateSigStatus,
                    SIGNER_UNKNOWN, detectedProtections, permRisk[0], permRisk[1], debugCert, v1Only);

            if (pkg == null) {
                String checksum = shouldComputeChecksums(infoMode, false, SIGNER_UNKNOWN, VERSION_DIFFERENT, unsignedScan)
                        ? sha256(effectiveApk) : "";
                return new ApkInstallAnalysis(false, null, versionName, versionCode, null, 0,
                        VERSION_DIFFERENT, SIGNER_UNKNOWN, false, checksum, null, archiveSubject, null,
                        archiveCert, null, candidateSigStatus, unsignedScan);
            }

            PackageInfo installedInfo;
            try {
                installedInfo = context.getPackageManager().getPackageInfo(pkg, signingFlags());
            } catch (Throwable e) {
                String checksum = shouldComputeChecksums(infoMode, false, SIGNER_UNKNOWN, VERSION_DIFFERENT, unsignedScan)
                        ? sha256(effectiveApk) : "";
                return new ApkInstallAnalysis(false, pkg, versionName, versionCode, null, 0,
                        VERSION_DIFFERENT, SIGNER_UNKNOWN, false, checksum, null, archiveSubject, null,
                        archiveCert, null, candidateSigStatus, unsignedScan);
            }
            if (installedInfo == null) {
                String checksum = shouldComputeChecksums(infoMode, false, SIGNER_UNKNOWN, VERSION_DIFFERENT, unsignedScan)
                        ? sha256(effectiveApk) : "";
                return new ApkInstallAnalysis(false, pkg, versionName, versionCode, null, 0,
                        VERSION_DIFFERENT, SIGNER_UNKNOWN, false, checksum, null, archiveSubject, null,
                        archiveCert, null, candidateSigStatus, unsignedScan);
            }

            long installedCode = ApkInfoUtil.getVersionCode(installedInfo);
            String installedName = installedInfo.versionName;
            int relation = installedCode == versionCode && eq(installedName, versionName)
                    ? VERSION_SAME
                    : installedCode > versionCode ? VERSION_OLDER
                    : installedCode < versionCode ? VERSION_NEWER : VERSION_DIFFERENT;

            String installedCert = installedSignerSha256(installedInfo);
            int signerRelation;
            if (TextUtils_isEmpty(installedCert) || TextUtils_isEmpty(archiveCert)) {
                signerRelation = SIGNER_UNKNOWN;
            } else {
                signerRelation = matchesInstalledSigner(installedInfo, archiveCert) ? SIGNER_SAME : SIGNER_DIFFERENT;
            }

            String installedSubject = subjectOf(installedSignerCert(installedInfo));

            io.github.abdurazaaqmohammed.re.apk.SecurityScanReport scan = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(candidateSigStatus,
                    signerRelation, detectedProtections, permRisk[0], permRisk[1], debugCert, v1Only);

            String checksum = "";
            String installedChecksum = null;
            boolean sameBytes = false;
            if (shouldComputeChecksums(infoMode, true, signerRelation, relation, scan)) {
                checksum = sha256(effectiveApk);
                String installedSource = installedInfo.applicationInfo == null ? null : installedInfo.applicationInfo.sourceDir;
                installedChecksum = TextUtils_isEmpty(installedSource) ? null : sha256(new File(installedSource));
                sameBytes = installedChecksum != null && installedChecksum.equals(checksum);

                // Also check if candidate matches any installed split in the app's install directory
                if (!sameBytes && installedSource != null) {
                    File installDir = new File(installedSource).getParentFile();
                    if (installDir != null && installDir.exists()) {
                        File candidateFileInDir = new File(installDir, effectiveApk.getName());
                        if (candidateFileInDir.exists()) {
                            String dirFileHash = sha256(candidateFileInDir);
                            if (!dirFileHash.isEmpty() && dirFileHash.equals(checksum)) {
                                sameBytes = true;
                                installedChecksum = dirFileHash;
                            }
                        }
                    }
                }
            }
            return new ApkInstallAnalysis(true, pkg, versionName, versionCode, installedName, installedCode,
                    relation, signerRelation, sameBytes, checksum, installedChecksum, archiveSubject,
                    installedSubject, archiveCert, installedCert, candidateSigStatus, scan);
        } finally {
            for (File temp : tempExtractedFiles) {
                if (temp != null && temp.exists()) {
                    temp.delete();
                }
            }
        }
    }

    private static boolean shouldComputeChecksums(String infoMode, boolean installed,
                                                  int signerRelation, int versionRelation,
                                                  io.github.abdurazaaqmohammed.re.apk.SecurityScanReport scan) {
        if (InstallerConfig.INFO_MODE_ALWAYS.equals(infoMode)) return true;
        if (!InstallerConfig.INFO_MODE_WHEN_SIGNATURE_DIFFERS.equals(infoMode)) return false;
        boolean highRisk = scan != null
                && scan.level == io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH;
        return signerRelation == SIGNER_DIFFERENT || highRisk
                || (installed && versionRelation == VERSION_OLDER);
    }

    private static int signingFlags() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }

    /** Union of protection names detected across every split, order-preserving. */
    private static List<String> collectProtections(List<File> apks) {
        Set<String> union = new LinkedHashSet<>();
        if (apks != null) {
            for (File apk : apks) {
                try {
                    io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector.Result r = io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector.detect(apk);
                    if (r != null && r.protections != null) union.addAll(r.protections);
                } catch (Throwable ignored) {
                    // Fail open: one unreadable split must not lose the rest.
                }
            }
        }
        return new ArrayList<>(union);
    }

    /**
     * Sibling-split APKs sitting next to {@code baseApk} (see the bundle note in
     * {@link #analyze}), kept only when they declare the same package so
     * unrelated APKs that merely share a folder never pollute the scan. Their
     * already-fetched PackageInfos are cached in {@code fetchedByPath}.
     */
    private static List<File> samePackageSiblings(Context context, File baseApk, String pkg,
                                                  Map<String, PackageInfo> fetchedByPath) {
        List<File> out = new ArrayList<>();
        if (context == null || baseApk == null || TextUtils_isEmpty(pkg)) return out;
        File dir = baseApk.getParentFile();
        if (dir == null || !dir.isDirectory()) return out;
        File[] files = dir.listFiles((d, name) -> name.toLowerCase(Locale.ROOT).endsWith(".apk"));
        if (files == null) return out;
        String basePath = baseApk.getAbsolutePath();
        for (File candidate : files) {
            if (candidate == null || !candidate.isFile()
                    || candidate.getAbsolutePath().equals(basePath)) {
                continue;
            }
            try {
                PackageInfo pi = context.getPackageManager().getPackageArchiveInfo(
                        candidate.getAbsolutePath(), PackageManager.GET_PERMISSIONS);
                if (pi != null && pkg.equals(pi.packageName)) {
                    out.add(candidate);
                    fetchedByPath.put(candidate.getAbsolutePath(), pi);
                }
            } catch (Throwable ignored) {
                // Fail open: skip a sibling that cannot be read.
            }
        }
        return out;
    }

    /**
     * Risk counts over the union of permission names across all splits
     * (deduplicated by full permission name), reusing PackageInfos already
     * fetched for the base APK and any cached siblings where available.
     */
    private static int[] permissionRiskCounts(Context context, List<File> apks, File baseApk,
                                              PackageInfo baseInfo,
                                              Map<String, PackageInfo> fetchedByPath) {
        try {
            Map<String, ApkPermissionAnalyzer.Entry> byName = new LinkedHashMap<>();
            if (apks != null) {
                for (File apk : apks) {
                    if (apk == null) continue;
                    String path = apk.getAbsolutePath();
                    PackageInfo pi = fetchedByPath == null ? null : fetchedByPath.get(path);
                    if (pi == null && baseInfo != null && baseApk != null
                            && path.equals(baseApk.getAbsolutePath())) {
                        pi = baseInfo;
                    }
                    if (pi == null) {
                        try {
                            pi = context.getPackageManager().getPackageArchiveInfo(
                                    path, PackageManager.GET_PERMISSIONS);
                        } catch (Throwable ignored) {
                        }
                    }
                    if (pi == null) continue;
                    if (fetchedByPath != null) fetchedByPath.put(path, pi);
                    for (ApkPermissionAnalyzer.Entry entry
                            : ApkPermissionAnalyzer.analyze(context, pi)) {
                        if (entry != null && entry.fullName != null) {
                            byName.putIfAbsent(entry.fullName, entry);
                        }
                    }
                }
            }
            return ApkPermissionAnalyzer.countByRisk(new ArrayList<>(byName.values()));
        } catch (Throwable ignored) {
            return new int[]{0, 0, 0};
        }
    }

    private static boolean isDebugCert(String subject) {
        return subject != null
                && subject.toLowerCase(Locale.ROOT).contains("cn=android debug");
    }

    /**
     * True when the scheme list (tokens such as "V1", "V2", "V3" from
     * {@link ApkSignatureInfo#getSchemes()}) contains v1 and no v2/v3/v3.1;
     * v4 only ever accompanies v3, so it also disqualifies v1-only.
     */
    private static boolean isV1Only(ApkSignatureInfo sig) {
        if (sig == null) return false;
        String schemes = sig.getSchemes();
        if (schemes == null || schemes.isEmpty()) return false;
        boolean v1 = false, v2 = false, v3 = false, v31 = false, v4 = false;
        for (String token : schemes.split("[^A-Za-z0-9.]+")) {
            switch (token.toUpperCase(Locale.ROOT)) {
                case "V1": v1 = true; break;
                case "V2": v2 = true; break;
                case "V3": v3 = true; break;
                case "V3.1": v31 = true; break;
                case "V4": v4 = true; break;
                default: break;
            }
        }
        return v1 && !v2 && !v3 && !v31 && !v4;
    }

    private static String installedSignerSha256(PackageInfo info) {
        try {
            Signature[] signatures = getInstalledSignatures(info);
            if (signatures == null || signatures.length == 0) return null;
            return CertUtil.formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(signatures[0].toByteArray()));
        } catch (Throwable t) {
            return null;
        }
    }

    private static Signature[] getInstalledSignatures(PackageInfo info) {
        if (info == null) return null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            SigningInfo si = info.signingInfo;
            if (si == null) return null;
            // Always prefer active content signers for current signer certificate
            Signature[] signers = si.getApkContentsSigners();
            if (signers != null && signers.length > 0) return signers;
            return si.getSigningCertificateHistory();
        }
        return info.signatures;
    }

    private static boolean matchesInstalledSigner(PackageInfo info, String archiveCert) {
        if (info == null || TextUtils_isEmpty(archiveCert)) return false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                SigningInfo si = info.signingInfo;
                if (si != null) {
                    Signature[] current = si.getApkContentsSigners();
                    if (matchesAny(current, archiveCert)) return true;
                    Signature[] history = si.getSigningCertificateHistory();
                    if (matchesAny(history, archiveCert)) return true;
                }
            }
            return matchesAny(info.signatures, archiveCert);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean matchesAny(Signature[] signatures, String archiveCert) {
        if (signatures == null || signatures.length == 0) return false;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (Signature sig : signatures) {
                if (sig == null) continue;
                String hex = CertUtil.formatHex(md.digest(sig.toByteArray()));
                md.reset();
                if (archiveCert.equalsIgnoreCase(hex)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String subjectOf(@Nullable X509Certificate cert) {
        if (cert == null) return null;
        try {
            String dn = CertUtil.formatPrincipal(cert.getSubjectX500Principal());
            if (dn != null && dn.length() > 120) dn = dn.substring(0, 120) + "…";
            return dn;
        } catch (Throwable t) {
            return null;
        }
    }

    private static X509Certificate installedSignerCert(PackageInfo info) {
        try {
            return toX509(getInstalledSignatures(info));
        } catch (Throwable t) {
            return null;
        }
    }

    /** SigningInfo hands back bare signatures; rebuild the certificate for the DN. */
    @Nullable
    private static X509Certificate toX509(Signature[] signatures) {
        if (signatures == null || signatures.length == 0) return null;
        try (InputStream in = new ByteArrayInputStream(signatures[0].toByteArray())) {
            return (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(in);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String sha256(X509Certificate cert) {
        if (cert == null) return null;
        try {
            return CertUtil.getSha256(cert);
        } catch (Throwable t) {
            return null;
        }
    }

    public static String sha256(File file) {
        if (file == null || !file.isFile()) return "";
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) md.update(buf, 0, n);
            return CertUtil.formatHex(md.digest());
        } catch (Throwable t) {
            return "";
        }
    }

    private static String shortHash(String full) {
        if (full == null) return "";
        String flat = full.replace(":", "");
        return flat.length() <= 16 ? flat : flat.substring(0, 16);
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    private static boolean TextUtils_isEmpty(String s) {
        return s == null || s.isEmpty();
    }

    /** Signer fingerprints of every archive in the list, for a bulk comparison. */
    public static List<String> signerFingerprints(List<File> apks) {
        List<String> out = new ArrayList<>();
        if (apks == null) return out;
        for (File f : apks) {
            try {
                ApkSignatureInfo info = ApkSignatureInfo.analyze(f);
                out.add(info == null ? null : sha256(info.getPrimaryCertificate()));
            } catch (Throwable t) {
                out.add(null);
            }
        }
        return out;
    }
}