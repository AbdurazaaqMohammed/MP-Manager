package io.github.abdu.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsApkTools {
    private UiPortsApkTools() {}
    public static io.github.abdu.domain.apk.tools.ApkSigningTools apkToolsSigning() { return ServiceBridge.services().apkToolsSigning(); }
    public static io.github.abdu.domain.apk.tools.OverlayProfileStore apkToolsOverlayProfiles() { return ServiceBridge.services().apkToolsOverlayProfiles(); }
    public static io.github.abdu.domain.apk.tools.FlutterInspect apkToolsFlutterInspect() { return ServiceBridge.services().apkToolsFlutterInspect(); }
    public static io.github.abdu.domain.apk.tools.ApkMoreMenuStore apkToolsMoreMenu() { return ServiceBridge.services().apkToolsMoreMenu(); }
    public static io.github.abdu.domain.apk.tools.DartStringsTool apkToolsDartStrings() { return ServiceBridge.services().apkToolsDartStrings(); }
    public static io.github.abdu.domain.apk.tools.ApkOverlayInjector apkToolsOverlayInjector() { return ServiceBridge.services().apkToolsOverlayInjector(); }
    public static io.github.abdu.domain.apk.tools.ApkInfoQuery apkToolsInfoQuery() { return ServiceBridge.services().apkToolsInfoQuery(); }
    public static io.github.abdu.domain.apk.tools.ApkIconQuery apkToolsIconQuery() { return ServiceBridge.services().apkToolsIconQuery(); }
    public static io.github.abdu.domain.apk.tools.FlutterSslPatch apkToolsFlutterSsl() { return ServiceBridge.services().apkToolsFlutterSsl(); }
    public static io.github.abdu.domain.apk.tools.ApkNativeLibTools apkToolsNativeLib() { return ServiceBridge.services().apkToolsNativeLib(); }
    public static io.github.abdu.domain.apk.tools.ApkArchiveWriteback apkToolsArchiveWriteback() { return ServiceBridge.services().apkToolsArchiveWriteback(); }
    public static io.github.abdu.domain.apk.tools.ApkResGuardTools apkToolsResGuard() { return ServiceBridge.services().apkToolsResGuard(); }
    public static io.github.abdu.domain.apk.tools.ApkCloneTools apkToolsClone() { return ServiceBridge.services().apkToolsClone(); }
    public static io.github.abdu.domain.apk.tools.ApkCompareTools apkToolsCompare() { return ServiceBridge.services().apkToolsCompare(); }
    public static io.github.abdu.domain.apk.tools.ApkIl2CppTools apkToolsIl2Cpp() { return ServiceBridge.services().apkToolsIl2Cpp(); }
    public static io.github.abdu.domain.apk.tools.ApkDexPatchTools apkToolsDexPatch() { return ServiceBridge.services().apkToolsDexPatch(); }
    public static io.github.abdu.domain.apk.tools.ApkPermissionQuery apkToolsPermissions() { return ServiceBridge.services().apkToolsPermissions(); }
    public static io.github.abdu.domain.apk.tools.ApkEditorSwitchTools apkToolsEditorSwitch() { return ServiceBridge.services().apkToolsEditorSwitch(); }
    public static io.github.abdu.domain.apk.tools.ApkEndpointTools apkToolsEndpoints() { return ServiceBridge.services().apkToolsEndpoints(); }
}
