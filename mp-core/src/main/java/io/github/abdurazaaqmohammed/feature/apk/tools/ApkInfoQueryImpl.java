package io.github.abdurazaaqmohammed.feature.apk.tools;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.feature.apk.ApkInfoUtil;
import io.github.abdurazaaqmohammed.domain.apk.flutter.FlutterDetector;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkArchiveFacts;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkInfoQuery;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPackageSummary;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;

import java.io.File;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Package metadata and central-directory query adapter. */
public final class ApkInfoQueryImpl implements ApkInfoQuery {

    private final Context appContext;

    public ApkInfoQueryImpl() {
        this(null);
    }

    public ApkInfoQueryImpl(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public ApkPackageSummary loadPackageSummary(File apkFile) {
        if (appContext == null || apkFile == null) return null;
        try {
            PackageInfo pi = ApkInfoUtil.getPackageInfo(appContext, apkFile);
            if (pi == null || pi.applicationInfo == null) return null;
            ApplicationInfo ai = pi.applicationInfo;
            String label = pi.packageName;
            try {
                CharSequence l = FeaturePortsHolder.get().apkPackageSource().loadApplicationLabel(ai);
                if (l != null) label = l.toString();
            } catch (Exception ignored) {
            }
            List<String> perms = new ArrayList<>();
            if (pi.requestedPermissions != null) {
                for (String p : pi.requestedPermissions) {
                    if (p != null) perms.add(p);
                }
            }
            boolean installed = isInstalled(pi.packageName);
            boolean downgrade = false;
            try {
                downgrade = ApkInfoUtil.isDowngrade(appContext, pi);
            } catch (Exception ignored) {
            }
            String installedVer = pi.packageName != null
                    ? ApkInfoUtil.getInstalledVersion(appContext, pi.packageName) : null;
            return new ApkPackageSummary(
                    label, pi.packageName, pi.versionName, ApkInfoUtil.getVersionCode(pi),
                    ai.targetSdkVersion, ApkInfoUtil.getMinSdk(pi), perms,
                    installed, downgrade, installedVer);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public ApkArchiveFacts scanArchive(File apkFile) {
        if (apkFile == null || !apkFile.isFile()) return new ApkArchiveFacts(0, false, false, false);
        boolean flutterPossible = apkFile.length() >= 1024;
        boolean badNames = false;
        int count = 0;
        boolean il2cpp = false;
        boolean libs = false;
        boolean flutter = false;
        try (ZipFile zf = new ZipFile(apkFile)) {
            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String name = e.getName();
                count++;
                if (name == null) {
                    badNames = true;
                    continue;
                }
                if (name.indexOf('\uFFFD') >= 0) badNames = true;
                if (!e.isDirectory() && name.startsWith("lib/") && name.endsWith(".so")) {
                    libs = true;
                    if (name.endsWith("/libil2cpp.so")) il2cpp = true;
                }
                if (flutterPossible && isFlutterEntry(name)) flutter = true;
            }
        } catch (Exception e) {
            return scanArchiveCompat(apkFile);
        }
        if (badNames) return scanArchiveCompat(apkFile);
        return new ApkArchiveFacts(count, il2cpp, libs, flutter);
    }

    private static ApkArchiveFacts scanArchiveCompat(File apkFile) {
        try {
            List<net.lingala.zip4j.model.FileHeader> headers = ZipCompat.listHeaders(apkFile);
            int count = headers == null ? 0 : headers.size();
            boolean il2cpp = false;
            boolean libs = false;
            boolean flutter = false;
            boolean flutterPossible = apkFile.length() >= 1024;
            if (headers != null) {
                for (net.lingala.zip4j.model.FileHeader h : headers) {
                    if (h == null || h.isDirectory()) continue;
                    String name = h.getFileName();
                    if (name == null) continue;
                    if (name.startsWith("lib/") && name.endsWith(".so")) {
                        libs = true;
                        if (name.endsWith("/libil2cpp.so")) il2cpp = true;
                    }
                    if (flutterPossible && isFlutterEntry(name)) flutter = true;
                }
            }
            return new ApkArchiveFacts(count, il2cpp, libs, flutter);
        } catch (Exception e) {
            return new ApkArchiveFacts(0, false, false, false);
        }
    }

    private static boolean isFlutterEntry(String name) {
        return name.contains(FlutterDetector.LIB_FLUTTER)
                || name.contains(FlutterDetector.LIB_APP)
                || name.startsWith(FlutterDetector.FLUTTER_ASSETS_DIR);
    }

    @Override
    public String androidVersionName(int sdk) {
        return ApkInfoUtil.getAndroidVersionName(sdk);
    }

    @Override
    public String permissionsText(File apkFile) {
        if (appContext == null || apkFile == null) return "";
        try {
            PackageInfo pi = ApkInfoUtil.getPackageInfo(appContext, apkFile);
            return pi == null ? "" : String.valueOf(ApkInfoUtil.getPermissions(pi));
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    public long totalUncompressedSize(File apkFile) {
        return apkFile == null ? 0L : ApkInfoUtil.getTotalSize(apkFile);
    }

    @Override
    public int entryCount(File apkFile) {
        return apkFile == null ? 0 : ApkInfoUtil.getEntryCount(apkFile);
    }

    /** One app-info query: a null context or package maps to the fallback. */
    private <T> T queryOr(String packageName, T fallback,
            java.util.function.Function<String, T> query) {
        if (appContext == null || packageName == null) return fallback;
        try {
            return query.apply(packageName);
        } catch (Exception e) {
            return fallback;
        }
    }

    @Override
    public boolean isInstalled(String packageName) {
        return queryOr(packageName, false, p -> ApkInfoUtil.isInstalled(appContext, p));
    }

    @Override
    public String installedVersion(String packageName) {
        return queryOr(packageName, null, p -> ApkInfoUtil.getInstalledVersion(appContext, p));
    }

    @Override
    public String packageNameOf(String apkPath) {
        if (appContext == null || apkPath == null) return "";
        try {
            PackageInfo pi = ApkInfoUtil.getPackageInfo(appContext, new File(apkPath));
            if (pi == null) return "";
            if (pi.packageName != null) return pi.packageName;
            return pi.applicationInfo != null && pi.applicationInfo.packageName != null
                    ? pi.applicationInfo.packageName : "";
        } catch (Exception e) {
            return "";
        }
    }
}
