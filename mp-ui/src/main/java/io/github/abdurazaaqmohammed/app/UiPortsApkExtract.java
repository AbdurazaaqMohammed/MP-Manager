package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsApkExtract {
    private UiPortsApkExtract() {}
    public static io.github.abdurazaaqmohammed.domain.apk.extract.ApkExtractPort apkExtractOperations() { return ServiceBridge.services().apkExtractOperations(); }
    public static io.github.abdurazaaqmohammed.domain.apk.extract.PackageInstallQueryPort apkExtractPackageInstallQuery() { return ServiceBridge.services().apkExtractPackageInstallQuery(); }
    public static io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallAnalysisPort apkExtractInstallAnalysis() { return ServiceBridge.services().apkExtractInstallAnalysis(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkPackageSourcePort apkPackageSource() { return ServiceBridge.services().apkPackageSource(); }
}
