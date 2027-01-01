package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsApkOpt {
    private UiPortsApkOpt() {}
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2SpecPort apkOptAapt2Specs() { return ServiceBridge.services().apkOptAapt2Specs(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSettings apkOptSettings() { return ServiceBridge.services().apkOptSettings(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBinaryPort apkOptAapt2Binary() { return ServiceBridge.services().apkOptAapt2Binary(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2OptimizePort apkOptAapt2Optimize() { return ServiceBridge.services().apkOptAapt2Optimize(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileStore apkOptAapt2Profiles() { return ServiceBridge.services().apkOptAapt2Profiles(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2DecompilePort apkOptAapt2Decompile() { return ServiceBridge.services().apkOptAapt2Decompile(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptOptimizePort apkOptOptimize() { return ServiceBridge.services().apkOptOptimize(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDeepOptimizePort apkOptDeepOptimize() { return ServiceBridge.services().apkOptDeepOptimize(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProtectPort apkOptProtect() { return ServiceBridge.services().apkOptProtect(); }
    public static io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMultiSelectionFactory apkOptMultiSelectionFactory() { return ServiceBridge.services().apkOptMultiSelectionFactory(); }
}
