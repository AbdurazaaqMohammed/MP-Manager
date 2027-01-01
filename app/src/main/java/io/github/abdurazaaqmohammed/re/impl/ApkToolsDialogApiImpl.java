package io.github.abdurazaaqmohammed.re.impl;

import io.github.abdurazaaqmohammed.re.api.ApkToolsDialogApi;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.re.api.ReHostHolder;
import io.github.abdurazaaqmohammed.re.apk.NativeLibPatcher;

import java.io.File;
import java.util.List;

/**
 * Delegates each APK info dialog launch to the app bind target. The engine
 * classes stay unchanged; only this adapter exposes them through the api.
 */
final class ApkToolsDialogApiImpl implements ApkToolsDialogApi {

    @Override
    public void showLogInjection(ReHost context, File file) {
        ReAppBinds.invoke("apkShowLogInjection", context, file);
    }

    @Override
    public void showFridaGadgetForApk(ReHost context, File apkFile, String fileName) {
        ReAppBinds.invoke("apkShowFridaGadget", context, apkFile, fileName);
    }

    @Override
    public void showJiaguUnpack(ReHost context, File file) {
        ReAppBinds.invoke("apkShowJiaguUnpack", context, file);
    }

    @Override
    public void showPrivacyAuditForApk(ReHost context, File apkFile, String fileName) {
        ReAppBinds.invoke("apkShowPrivacyAudit", context, apkFile, fileName);
    }

    @Override
    public void showSignatureInfo(ReHost context, File apk) {
        ReAppBinds.invoke("apkShowSignatureInfo", context, apk);
    }

    @Override
    public void promptDecompileAction(android.app.Activity activity, List<File> dexFiles,
                                      File zipFile, String baseName, Runnable onBrowseJava) {
        ReHost host = ReHostHolder.host();
        if (host != null) host.promptDecompileAction(dexFiles, zipFile, baseName, onBrowseJava);
    }

    @Override
    public String[] nativeLibPatchTypes() {
        return NativeLibPatcher.PATCH_TYPES;
    }
}
