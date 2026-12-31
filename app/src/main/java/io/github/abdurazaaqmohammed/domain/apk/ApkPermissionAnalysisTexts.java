package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Display text for permission descriptions and protection summaries. The
 * composition root resolves the values from the app string resources; the
 * feature layer never reads resources. Format fields keep the raw pattern;
 * use sites apply String.format.
 */
public record ApkPermissionAnalysisTexts(String descForegroundService, String descDynamicReceiver,
                                         String descPush, String descBadge,
                                         String descHardware, String descDeclaredByApk,
                                         String descCustomFallback, String protApkDeclared,
                                         String protCustom, String protDangerous,
                                         String protSignature, String protNormal,
                                         String protPrivileged, String protAppop) {
}
