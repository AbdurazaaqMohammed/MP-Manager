package io.github.abdurazaaqmohammed.re.impl;

import io.github.abdurazaaqmohammed.re.api.ApkToolsDialogApi;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.re.api.ReHostHolder;
import io.github.abdurazaaqmohammed.ui.apk.signing.JiaguUnpackDialog;
import io.github.abdurazaaqmohammed.re.apk.NativeLibPatcher;
import io.github.abdurazaaqmohammed.ui.apk.SignatureInfoDialog;
import io.github.abdurazaaqmohammed.ui.apk.frida.FridaGadgetDialog;
import io.github.abdurazaaqmohammed.ui.apk.loginjection.LogInjectionDialog;
import io.github.abdurazaaqmohammed.ui.apk.privacy.PrivacyAuditDialog;

import java.io.File;
import java.util.List;

/**
 * Delegates each APK info dialog launch to its engine class. The engine
 * classes stay unchanged; only this adapter exposes them through the api.
 */
final class ApkToolsDialogApiImpl implements ApkToolsDialogApi {

    @Override
    public void showLogInjection(ReHost context, File file) {
        LogInjectionDialog.show(context, file);
    }

    @Override
    public void showFridaGadgetForApk(ReHost context, File apkFile, String fileName) {
        FridaGadgetDialog.showForApk(context, apkFile, fileName);
    }

    @Override
    public void showJiaguUnpack(ReHost context, File file) {
        JiaguUnpackDialog.show(context, file);
    }

    @Override
    public void showPrivacyAuditForApk(ReHost context, File apkFile, String fileName) {
        PrivacyAuditDialog.showForApk(context, apkFile, fileName);
    }

    @Override
    public void showSignatureInfo(ReHost context, File apk) {
        SignatureInfoDialog.show((androidx.appcompat.app.AppCompatActivity) context.context(), apk);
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
