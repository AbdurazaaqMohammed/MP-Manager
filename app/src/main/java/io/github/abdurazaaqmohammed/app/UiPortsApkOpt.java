package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsApkOpt {
    private UiPortsApkOpt() {}
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2SpecPort apkOptAapt2Specs() { return ServiceLocator.get().apkOptAapt2Specs(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSettings apkOptSettings() { return ServiceLocator.get().apkOptSettings(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBinaryPort apkOptAapt2Binary() { return ServiceLocator.get().apkOptAapt2Binary(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2OptimizePort apkOptAapt2Optimize() { return ServiceLocator.get().apkOptAapt2Optimize(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileStore apkOptAapt2Profiles() { return ServiceLocator.get().apkOptAapt2Profiles(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2DecompilePort apkOptAapt2Decompile() { return ServiceLocator.get().apkOptAapt2Decompile(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptOptimizePort apkOptOptimize() { return ServiceLocator.get().apkOptOptimize(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDeepOptimizePort apkOptDeepOptimize() { return ServiceLocator.get().apkOptDeepOptimize(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProtectPort apkOptProtect() { return ServiceLocator.get().apkOptProtect(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMultiSelectionFactory apkOptMultiSelectionFactory() { return ServiceLocator.get().apkOptMultiSelectionFactory(); }
}
