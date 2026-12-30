package io.github.abdurazaaqmohammed.re.api;

import java.io.File;

/**
 * Signature workflows that the APK info screen starts through constructor
 * injection. {@code re.apk.ApkSignatureTools} implements this interface, so
 * screen code holds the interface and the engine stays inside the re domain.
 */
public interface ApkSignatureDialogsApi {

    /** Shows the signature health report for one APK. */
    void showSignatureHealthDialog(File apk);
}
