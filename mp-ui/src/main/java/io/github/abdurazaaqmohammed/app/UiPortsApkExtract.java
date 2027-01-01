package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsApkExtract {
    private UiPortsApkExtract() {}
    public static io.github.abdurazaaqmohammed.domain.apk.extract.ApkExtractPort apkExtractOperations() { return ServiceLocator.get().apkExtractOperations(); }
    public static io.github.abdurazaaqmohammed.domain.apk.extract.PackageInstallQueryPort apkExtractPackageInstallQuery() { return ServiceLocator.get().apkExtractPackageInstallQuery(); }
    public static io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallAnalysisPort apkExtractInstallAnalysis() { return ServiceLocator.get().apkExtractInstallAnalysis(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkPackageSourcePort apkPackageSource() { return ServiceLocator.get().apkPackageSource(); }
}
