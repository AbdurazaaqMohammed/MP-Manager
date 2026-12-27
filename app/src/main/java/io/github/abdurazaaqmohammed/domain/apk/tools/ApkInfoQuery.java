package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;

/** Package metadata, archive central-directory facts, and installed-package checks. */
public interface ApkInfoQuery {

    /** Returns parsed summary for an APK, or null when the package parser rejects it. */
    ApkPackageSummary loadPackageSummary(File apkFile);

    ApkArchiveFacts scanArchive(File apkFile);

    String androidVersionName(int sdk);

    String permissionsText(File apkFile);

    long totalUncompressedSize(File apkFile);

    int entryCount(File apkFile);

    boolean isInstalled(String packageName);

    String installedVersion(String packageName);

    String packageNameOf(String apkPath);
}
