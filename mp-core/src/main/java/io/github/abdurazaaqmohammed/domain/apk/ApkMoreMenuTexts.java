package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Display text for the APK more-menu actions. The composition root resolves
 * the values from the app string resources; the feature layer never reads
 * resources.
 */
public record ApkMoreMenuTexts(String signApk, String optimizeApk,
                               String aapt2Optimize, String decompile,
                               String decompileToJavaJadx, String refactorObfuscatedResourceNames,
                               String protectReandroidApkeditor, String cloneApk,
                               String addToastDialog, String removeAllToasts,
                               String logInjectTitle, String sigHealth,
                               String quickEdit, String xmlTranslationMode,
                               String manifestToggles, String hardeningTitle,
                               String permissions, String npatchIntegrated,
                               String multiplexApk, String il2cppDumpNative,
                               String patchNativeLibs, String flutterTools,
                               String fridaGadget, String jiaguUnpack,
                               String privacyAuditTitle,
                               String apkEndpointsTitle) {
}
