package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.util.List;

/** Permission risk classification, descriptions, and summary formatting. */
public interface ApkPermissionQuery {

    List<ApkPermissionItem> analyzePermissions(File apkFile);

    ApkPermissionItem analyzeSinglePermission(String permission, List<String> declaredByApk);

    ApkPermissionCounts countByRisk(List<ApkPermissionItem> items);

    String formatPlainSummary(List<ApkPermissionItem> items);

    String shortComment(String permission);

    String riskLabel(ApkPermissionRisk risk);
}
