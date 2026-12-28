package io.github.abdurazaaqmohammed.re.impl.apktools.extract;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import androidx.preference.PreferenceManager;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallAnalysisPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallComparison;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkSigningConfig;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.domain.apk.extract.ProtectionInfo;
import io.github.abdurazaaqmohammed.domain.apk.extract.SecurityReasonCode;
import io.github.abdurazaaqmohammed.domain.apk.extract.SecurityRiskLevel;
import io.github.abdurazaaqmohammed.domain.apk.extract.SecurityScanInfo;
import io.github.abdurazaaqmohammed.domain.apk.extract.SecurityScanReasonInfo;
import io.github.abdurazaaqmohammed.domain.apk.extract.SignatureVerifyStatus;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.internal.InstallerConfig;
import io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector;
import io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo;
import io.github.abdurazaaqmohammed.re.apk.SecurityScanReport;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.util.hash.PasswordEncryptor;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.utils.CertUtil;

/** Bridges pre-install analysis, signature/protection checks, and signing to RE engines. */
public final class ApkInstallAnalysisBridge implements ApkInstallAnalysisPort {

    private static final Map<String, String> SIG_LABEL_CACHE = new ConcurrentHashMap<>();
    private static final String DEFAULT_SIGNED_BY = "Android Gradle 8.0.2";

    private final Context appContext;

    public ApkInstallAnalysisBridge(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    @Override
    public ApkInstallComparison analyzeInstallCandidate(File apk) {
        return analyzeInstallCandidate(apk, null);
    }

    @Override
    public ApkInstallComparison analyzeInstallCandidate(File apk, List<File> explicitSplits) {
        File effectiveApk = apk;
        List<File> tempExtractedFiles = new ArrayList<>();
        List<File> bundleSplits = new ArrayList<>();
        if (apk != null && apk.exists()) {
            String name = apk.getName().toLowerCase(Locale.ROOT);
            boolean isArchive = name.endsWith(".apks") || name.endsWith(".xapk")
                    || name.endsWith(".apkm") || name.endsWith(".aspk") || name.endsWith(".zip");
            if (isArchive) {
                try (ZipFile zf = new ZipFile(apk)) {
                    List<ZipEntry> apkEntries = new ArrayList<>();
                    ZipEntry baseEntry = null;
                    ZipEntry firstApkEntry = null;
                    Enumeration<? extends ZipEntry> entries = zf.entries();
                    while (entries.hasMoreElements()) {
                        ZipEntry ze = entries.nextElement();
                        String en = ze.getName().toLowerCase(Locale.ROOT);
                        if (ze.isDirectory() || !en.endsWith(".apk")) continue;
                        apkEntries.add(ze);
                        if (firstApkEntry == null) firstApkEntry = ze;
                        if (baseEntry == null && isBaseEntryName(en)) baseEntry = ze;
                    }
                    if (baseEntry == null) baseEntry = firstApkEntry;
                    long stamp = System.currentTimeMillis();
                    int index = 0;
                    for (ZipEntry ze : apkEntries) {
                        File extracted = new File(appContext.getCacheDir(),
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
                if (effectiveApk != null) {
                    archive = appContext.getPackageManager().getPackageArchiveInfo(
                            effectiveApk.getAbsolutePath(), PackageManager.GET_PERMISSIONS);
                }
                if (archive != null) {
                    pkg = archive.packageName;
                    versionName = archive.versionName;
                    versionCode = versionCodeOf(archive);
                }
            } catch (Throwable ignored) {
            }

            String infoMode = InstallerConfig.getInstallInfoMode(appContext);

            ApkSignatureInfo archiveSig = null;
            try {
                archiveSig = effectiveApk != null ? ApkSignatureInfo.analyze(effectiveApk) : null;
            } catch (Throwable ignored) {
            }
            String archiveCert = archiveSig == null ? null : certSha256(archiveSig.getPrimaryCertificate());
            String archiveSubject = archiveSig == null ? null : subjectOf(archiveSig.getPrimaryCertificate());

            int candidateSigStatus = archiveSig == null
                    ? ApkSignatureInfo.STATUS_UNKNOWN : archiveSig.getStatus();
            boolean debugCert = isDebugCert(archiveSubject);
            boolean v1Only = isV1Only(archiveSig);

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
                splitFiles.addAll(samePackageSiblings(effectiveApk, pkg, fetchedByPath));
            }

            List<String> detectedProtections = collectProtections(splitFiles);
            int[] permRisk = InstallPermissionRisk.countRisk(appContext, splitFiles, effectiveApk,
                    archive, fetchedByPath);
            SecurityScanReport unsignedScan = SecurityScanReport.build(candidateSigStatus,
                    ApkInstallComparison.SIGNER_UNKNOWN, detectedProtections, permRisk[0],
                    permRisk[1], debugCert, v1Only);

            if (pkg == null) {
                String checksum = shouldComputeChecksums(infoMode, false, ApkInstallComparison.SIGNER_UNKNOWN,
                        ApkInstallComparison.VERSION_DIFFERENT, unsignedScan) ? sha256Hex(effectiveApk) : "";
                return buildComparison(false, null, versionName, versionCode, null, 0,
                        ApkInstallComparison.VERSION_DIFFERENT, ApkInstallComparison.SIGNER_UNKNOWN,
                        false, checksum, null, archiveSubject, null, archiveCert, null,
                        candidateSigStatus, unsignedScan);
            }

            PackageInfo installedInfo;
            try {
                installedInfo = appContext.getPackageManager().getPackageInfo(pkg, signingFlags());
            } catch (Throwable e) {
                installedInfo = null;
            }
            if (installedInfo == null) {
                String checksum = shouldComputeChecksums(infoMode, false, ApkInstallComparison.SIGNER_UNKNOWN,
                        ApkInstallComparison.VERSION_DIFFERENT, unsignedScan) ? sha256Hex(effectiveApk) : "";
                return buildComparison(false, pkg, versionName, versionCode, null, 0,
                        ApkInstallComparison.VERSION_DIFFERENT, ApkInstallComparison.SIGNER_UNKNOWN,
                        false, checksum, null, archiveSubject, null, archiveCert, null,
                        candidateSigStatus, unsignedScan);
            }

            long installedCode = versionCodeOf(installedInfo);
            String installedName = installedInfo.versionName;
            int relation = installedCode == versionCode && eq(installedName, versionName)
                    ? ApkInstallComparison.VERSION_SAME
                    : installedCode > versionCode ? ApkInstallComparison.VERSION_OLDER
                    : installedCode < versionCode ? ApkInstallComparison.VERSION_NEWER
                    : ApkInstallComparison.VERSION_DIFFERENT;

            String installedCert = installedSignerSha256(installedInfo);
            int signerRelation;
            if (isEmpty(installedCert) || isEmpty(archiveCert)) {
                signerRelation = ApkInstallComparison.SIGNER_UNKNOWN;
            } else {
                signerRelation = matchesInstalledSigner(installedInfo, archiveCert)
                        ? ApkInstallComparison.SIGNER_SAME : ApkInstallComparison.SIGNER_DIFFERENT;
            }

            String installedSubject = subjectOf(installedSignerCert(installedInfo));
            SecurityScanReport scan = SecurityScanReport.build(candidateSigStatus, signerRelation,
                    detectedProtections, permRisk[0], permRisk[1], debugCert, v1Only);

            String checksum = "";
            String installedChecksum = null;
            boolean sameBytes = false;
            if (shouldComputeChecksums(infoMode, true, signerRelation, relation, scan)) {
                checksum = sha256Hex(effectiveApk);
                String installedSource = installedInfo.applicationInfo == null
                        ? null : installedInfo.applicationInfo.sourceDir;
                installedChecksum = isEmpty(installedSource) ? null : sha256Hex(new File(installedSource));
                sameBytes = installedChecksum != null && installedChecksum.equals(checksum);

                if (!sameBytes && installedSource != null) {
                    File installDir = new File(installedSource).getParentFile();
                    if (installDir != null && installDir.exists() && effectiveApk != null) {
                        File candidateInDir = new File(installDir, effectiveApk.getName());
                        if (candidateInDir.exists()) {
                            String dirHash = sha256Hex(candidateInDir);
                            if (!dirHash.isEmpty() && dirHash.equals(checksum)) {
                                sameBytes = true;
                                installedChecksum = dirHash;
                            }
                        }
                    }
                }
            }
            return buildComparison(true, pkg, versionName, versionCode, installedName, installedCode,
                    relation, signerRelation, sameBytes, checksum, installedChecksum, archiveSubject,
                    installedSubject, archiveCert, installedCert, candidateSigStatus, scan);
        } finally {
            for (File temp : tempExtractedFiles) {
                if (temp != null && temp.exists()) temp.delete();
            }
        }
    }

    private static boolean isBaseEntryName(String en) {
        return en.equals("base.apk") || en.endsWith("/base.apk")
                || en.equals("base-master.apk") || en.endsWith("/base-master.apk")
                || en.equals("master.apk") || en.equals("main.apk")
                || en.equals("standalone.apk");
    }

    private static ApkInstallComparison buildComparison(boolean installed, String pkg,
                                                        String versionName, long versionCode,
                                                        String installedName, long installedCode,
                                                        int relation, int signerRelation,
                                                        boolean sameBytes, String checksum,
                                                        String installedChecksum, String signerSubject,
                                                        String installedSubject, String signerCert,
                                                        String installedCert, int sigStatus,
                                                        SecurityScanReport report) {
        return new ApkInstallComparison(installed, pkg, versionName, versionCode, installedName,
                installedCode, relation, signerRelation, sameBytes, checksum, installedChecksum,
                signerSubject, installedSubject, signerCert, installedCert, sigStatus,
                toScanInfo(report));
    }

    private static SecurityScanInfo toScanInfo(SecurityScanReport report) {
        if (report == null) return null;
        SecurityRiskLevel level;
        if (report.level == SecurityScanReport.Level.HIGH) level = SecurityRiskLevel.HIGH;
        else if (report.level == SecurityScanReport.Level.MEDIUM) level = SecurityRiskLevel.MEDIUM;
        else level = SecurityRiskLevel.LOW;
        List<SecurityScanReasonInfo> reasons = new ArrayList<>();
        if (report.reasons != null) {
            for (SecurityScanReport.Reason r : report.reasons) {
                if (r == null || r.code == null) continue;
                reasons.add(new SecurityScanReasonInfo(
                        SecurityReasonCode.valueOf(r.code.name()), r.count, r.names));
            }
        }
        return new SecurityScanInfo(level, report.score, reasons);
    }

    private static boolean shouldComputeChecksums(String infoMode, boolean installed,
                                                  int signerRelation, int versionRelation,
                                                  SecurityScanReport scan) {
        if (InstallerConfig.INFO_MODE_ALWAYS.equals(infoMode)) return true;
        if (!InstallerConfig.INFO_MODE_WHEN_SIGNATURE_DIFFERS.equals(infoMode)) return false;
        boolean highRisk = scan != null && scan.level == SecurityScanReport.Level.HIGH;
        return signerRelation == ApkInstallComparison.SIGNER_DIFFERENT || highRisk
                || (installed && versionRelation == ApkInstallComparison.VERSION_OLDER);
    }

    private static int signingFlags() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }

    private static long versionCodeOf(PackageInfo pi) {
        if (pi == null) return 0;
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? pi.getLongVersionCode() : pi.versionCode;
    }

    private static List<String> collectProtections(List<File> apks) {
        Set<String> union = new LinkedHashSet<>();
        if (apks != null) {
            for (File apk : apks) {
                try {
                    ApkProtectionDetector.Result r = ApkProtectionDetector.detect(apk);
                    if (r != null && r.protections != null) union.addAll(r.protections);
                } catch (Throwable ignored) {
                }
            }
        }
        return new ArrayList<>(union);
    }

    private List<File> samePackageSiblings(File baseApk, String pkg,
                                           Map<String, PackageInfo> fetchedByPath) {
        List<File> out = new ArrayList<>();
        if (appContext == null || baseApk == null || isEmpty(pkg)) return out;
        File dir = baseApk.getParentFile();
        if (dir == null || !dir.isDirectory()) return out;
        File[] files = dir.listFiles((d, name) -> name.toLowerCase(Locale.ROOT).endsWith(".apk"));
        if (files == null) return out;
        String basePath = baseApk.getAbsolutePath();
        for (File candidate : files) {
            if (candidate == null || !candidate.isFile()
                    || candidate.getAbsolutePath().equals(basePath)) continue;
            try {
                PackageInfo pi = appContext.getPackageManager().getPackageArchiveInfo(
                        candidate.getAbsolutePath(), PackageManager.GET_PERMISSIONS);
                if (pi != null && pkg.equals(pi.packageName)) {
                    out.add(candidate);
                    fetchedByPath.put(candidate.getAbsolutePath(), pi);
                }
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static boolean isDebugCert(String subject) {
        return subject != null && subject.toLowerCase(Locale.ROOT).contains("cn=android debug");
    }

    private static boolean isV1Only(ApkSignatureInfo sig) {
        if (sig == null) return false;
        String schemes = sig.getSchemes();
        if (schemes == null || schemes.isEmpty()) return false;
        boolean v1 = false, v2 = false, v3 = false, v31 = false, v4 = false;
        for (String token : schemes.split("[^A-Za-z0-9.]+")) {
            switch (token.toUpperCase(Locale.ROOT)) {
                case "V1":
                    v1 = true;
                    break;
                case "V2":
                    v2 = true;
                    break;
                case "V3":
                    v3 = true;
                    break;
                case "V3.1":
                    v31 = true;
                    break;
                case "V4":
                    v4 = true;
                    break;
                default:
                    break;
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
            Signature[] signers = si.getApkContentsSigners();
            if (signers != null && signers.length > 0) return signers;
            return si.getSigningCertificateHistory();
        }
        return info.signatures;
    }

    private static boolean matchesInstalledSigner(PackageInfo info, String archiveCert) {
        if (info == null || isEmpty(archiveCert)) return false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                SigningInfo si = info.signingInfo;
                if (si != null) {
                    if (matchesAny(si.getApkContentsSigners(), archiveCert)) return true;
                    if (matchesAny(si.getSigningCertificateHistory(), archiveCert)) return true;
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

    private static String subjectOf(X509Certificate cert) {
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

    private static X509Certificate toX509(Signature[] signatures) {
        if (signatures == null || signatures.length == 0) return null;
        try (InputStream in = new ByteArrayInputStream(signatures[0].toByteArray())) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String certSha256(X509Certificate cert) {
        if (cert == null) return null;
        try {
            return CertUtil.getSha256(cert);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }

    @Override
    public List<String> signerFingerprints(List<File> apks) {
        List<String> out = new ArrayList<>();
        if (apks == null) return out;
        for (File f : apks) {
            try {
                ApkSignatureInfo info = ApkSignatureInfo.analyze(f);
                out.add(info == null ? null : certSha256(info.getPrimaryCertificate()));
            } catch (Throwable t) {
                out.add(null);
            }
        }
        return out;
    }

    @Override
    public String resolveSignatureLabel(File apk) {
        if (apk == null) return "Unknown";
        String cacheKey = apk.getAbsolutePath() + "_" + apk.lastModified();
        String cached = SIG_LABEL_CACHE.get(cacheKey);
        if (cached != null) return cached;
        try {
            ApkSignatureInfo info = ApkSignatureInfo.analyze(apk);
            String label = info != null ? info.getStatusLabel() : null;
            if (label != null) SIG_LABEL_CACHE.put(cacheKey, label);
            return label != null ? label : "Unknown";
        } catch (Exception e) {
            return "Unknown";
        }
    }

    @Override
    public SignatureVerifyStatus getSignatureStatus(File apk) {
        if (apk == null) return SignatureVerifyStatus.UNKNOWN;
        try {
            ApkSignatureInfo info = ApkSignatureInfo.analyze(apk);
            if (info == null) return SignatureVerifyStatus.UNKNOWN;
            switch (info.getStatus()) {
                case ApkSignatureInfo.STATUS_VERIFIED:
                    return SignatureVerifyStatus.VERIFIED;
                case ApkSignatureInfo.STATUS_INVALID:
                    return SignatureVerifyStatus.INVALID;
                case ApkSignatureInfo.STATUS_NOT_SIGNED:
                    return SignatureVerifyStatus.NOT_SIGNED;
                default:
                    return SignatureVerifyStatus.UNKNOWN;
            }
        } catch (Exception ignored) {
            return SignatureVerifyStatus.UNKNOWN;
        }
    }

    @Override
    public ProtectionInfo checkProtection(File target) {
        try {
            ApkProtectionDetector.Result r = ApkProtectionDetector.detect(target);
            return new ProtectionInfo(r != null && r.isProtected,
                    r != null ? r.getSummary() : "", r != null ? r.protections : null);
        } catch (Throwable t) {
            return new ProtectionInfo(false, "", null);
        }
    }

    @Override
    public String sha256Hex(File file) {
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

    @Override
    public String getInstallInfoMode() {
        return InstallerConfig.getInstallInfoMode(appContext);
    }

    @Override
    public void setInstallInfoMode(String mode) {
        InstallerConfig.setInstallInfoMode(appContext, mode);
    }

    @Override
    public boolean shouldShowInstallInfo(ApkInstallComparison analysis) {
        if (analysis == null) return false;
        String mode = InstallerConfig.getInstallInfoMode(appContext);
        if (InstallerConfig.INFO_MODE_ALWAYS.equals(mode)) return true;
        if (InstallerConfig.INFO_MODE_WHEN_SIGNATURE_DIFFERS.equals(mode)) {
            return analysis.isDifferentSigner() || analysis.isHighRiskScan()
                    || (analysis.installed && analysis.isDowngrade());
        }
        return false;
    }

    @Override
    public boolean isPrivilegedDowngradeReady() {
        try {
            return (PrivilegeManager.Root.isRootAvailableCached(appContext)
                    && PrivilegeManager.Root.isSilentInstallEnabled(appContext))
                    || PrivilegeManager.Installer.isShizukuSilentReady(appContext);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public ApkSigningConfig loadSavedSigningConfig() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(appContext);
        String keyPath;
        try {
            keyPath = prefs.getString("keyPath", FileUtils.getDebugKeystore(appContext).getPath());
        } catch (Exception e) {
            keyPath = prefs.getString("keyPath", "");
        }
        boolean v1 = prefs.getBoolean("v1", true);
        boolean v2 = prefs.getBoolean("v2", true);
        boolean v3 = prefs.getBoolean("v3", true);
        boolean v4 = prefs.getBoolean("v4", false);
        boolean zipalign = prefs.getBoolean("zipalign", true);
        String signedBy = prefs.getString("signedBy", DEFAULT_SIGNED_BY);
        String keyAlias = prefs.getString("keyAlias", null);

        String password = "";
        File keyFile = new File(keyPath);
        String lower = keyPath.toLowerCase(Locale.ROOT);
        if (lower.endsWith("debug.keystore")) {
            password = "android";
        } else if (SignWrapper.isPk8OrPemPath(keyPath) && !SignWrapper.requiresPassword(keyFile)) {
            password = null;
        } else if (prefs.getBoolean("save_password", false)) {
            String stored = storedPassword(prefs);
            String verified = stored == null ? null
                    : SignWrapper.resolveVerifiedPassword(keyFile, stored);
            password = verified != null ? verified : "";
        }
        return new ApkSigningConfig(keyPath, password, v1, v2, v3, v4, zipalign, signedBy, keyAlias);
    }

    private static String storedPassword(SharedPreferences prefs) {
        String stored = PasswordEncryptor.tryDecryptString(prefs.getString("keyPass", ""));
        if (stored == null) prefs.edit().remove("keyPass").apply();
        return stored;
    }

    @Override
    public String resolveVerifiedPassword(String keyPath, String password) {
        if (keyPath == null) return null;
        return SignWrapper.resolveVerifiedPassword(new File(keyPath), password);
    }

    @Override
    public boolean requiresPassword(String keyPath) {
        return keyPath != null && SignWrapper.requiresPassword(new File(keyPath));
    }

    @Override
    public void signApkFiles(List<File> files, ApkSigningConfig config, OperationProgress progress)
            throws Exception {
        if (config == null || config.keyPath == null || files == null) return;
        SignWrapper sw = new SignWrapper(new File(config.keyPath), config.password,
                config.v1, config.v2, config.v3, config.v4, config.signedBy,
                config.zipalign, config.keyAlias);
        io.github.abdurazaaqmohammed.util.io.TransferControl transfer = new io.github.abdurazaaqmohammed.util.io.TransferControl();
        try (io.github.abdurazaaqmohammed.util.io.TransferControlLink link =
                     io.github.abdurazaaqmohammed.util.io.TransferControlLink.start(
                             transfer, progress == null ? null : progress::isCancelled)) {
            sw.setControl(transfer);
            int total = files.size();
            for (int i = 0; i < total; i++) {
                File f = files.get(i);
                if (f == null) continue;
                checkSigningProgress(progress, i, total, f.getName());
                sw.signApk(f);
                if (progress != null) progress.update(i + 1, total);
            }
            if (progress != null) {
                if (progress.isCancelled() || Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException("Signing cancelled");
                }
                progress.checkpoint();
            }
        } finally {
            sw.setControl(null);
        }
    }

    private static void checkSigningProgress(OperationProgress progress, int done, int total,
                                             String name) throws IOException {
        if (progress == null) {
            if (Thread.currentThread().isInterrupted()) {
                throw new TransferCancelledException("Signing cancelled");
            }
            return;
        }
        if (progress.isCancelled() || Thread.currentThread().isInterrupted()) {
            throw new TransferCancelledException("Signing cancelled");
        }
        progress.checkpoint();
        progress.update(done, total);
        progress.onMessage(name);
    }
}
