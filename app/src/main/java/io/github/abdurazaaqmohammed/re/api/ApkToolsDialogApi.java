package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.util.List;

/**
 * Dialog launches behind the APK info More menu. Screen code calls these
 * methods instead of the {@code re.apk} dialog classes. Signatures expose
 * files, strings, the host interface, and {@code Runnable} callbacks only.
 * Obtain an instance through {@link ApkToolsDialogHolder}.
 */
public interface ApkToolsDialogApi {

    /** Shows the log-injection dialog for one APK. */
    void showLogInjection(ReHost context, File file);

    /** Shows the Frida gadget dialog for one APK. */
    void showFridaGadgetForApk(ReHost context, File apkFile, String fileName);

    /** Shows the Jiagu unpack dialog for one APK. */
    void showJiaguUnpack(ReHost context, File file);

    /** Shows the privacy audit dialog for one APK. */
    void showPrivacyAuditForApk(ReHost context, File apkFile, String fileName);

    /** Shows the certificate and scheme report for one APK. */
    void showSignatureInfo(ReHost context, File apk);

    /** Shows the decompile prompt for extracted dex files. */
    void promptDecompileAction(android.app.Activity activity, List<File> dexFiles, File zipFile,
                               String baseName, Runnable onBrowseJava);

    /** Returns the LibPatcher patch type names. */
    String[] nativeLibPatchTypes();
}
