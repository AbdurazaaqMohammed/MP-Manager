package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsApkTools {
    private UiPortsApkTools() {}
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkSigningTools apkToolsSigning() { return ServiceLocator.get().apkToolsSigning(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.OverlayProfileStore apkToolsOverlayProfiles() { return ServiceLocator.get().apkToolsOverlayProfiles(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.FlutterInspect apkToolsFlutterInspect() { return ServiceLocator.get().apkToolsFlutterInspect(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkMoreMenuStore apkToolsMoreMenu() { return ServiceLocator.get().apkToolsMoreMenu(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.DartStringsTool apkToolsDartStrings() { return ServiceLocator.get().apkToolsDartStrings(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkOverlayInjector apkToolsOverlayInjector() { return ServiceLocator.get().apkToolsOverlayInjector(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkInfoQuery apkToolsInfoQuery() { return ServiceLocator.get().apkToolsInfoQuery(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkIconQuery apkToolsIconQuery() { return ServiceLocator.get().apkToolsIconQuery(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.FlutterSslPatch apkToolsFlutterSsl() { return ServiceLocator.get().apkToolsFlutterSsl(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkNativeLibTools apkToolsNativeLib() { return ServiceLocator.get().apkToolsNativeLib(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkArchiveWriteback apkToolsArchiveWriteback() { return ServiceLocator.get().apkToolsArchiveWriteback(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkResGuardTools apkToolsResGuard() { return ServiceLocator.get().apkToolsResGuard(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkCloneTools apkToolsClone() { return ServiceLocator.get().apkToolsClone(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkCompareTools apkToolsCompare() { return ServiceLocator.get().apkToolsCompare(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkIl2CppTools apkToolsIl2Cpp() { return ServiceLocator.get().apkToolsIl2Cpp(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkDexPatchTools apkToolsDexPatch() { return ServiceLocator.get().apkToolsDexPatch(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionQuery apkToolsPermissions() { return ServiceLocator.get().apkToolsPermissions(); }
    public static io.github.abdurazaaqmohammed.domain.apk.tools.ApkEditorSwitchTools apkToolsEditorSwitch() { return ServiceLocator.get().apkToolsEditorSwitch(); }
}
