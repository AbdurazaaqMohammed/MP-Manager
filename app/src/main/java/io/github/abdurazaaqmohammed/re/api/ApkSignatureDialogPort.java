package io.github.abdurazaaqmohammed.re.api;


import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;

/** UI boundary port for signature tools dialogs. */
public interface ApkSignatureDialogPort {

    /** Shows the signature info dialog for one APK. */
    void showSignatureInfo(ReHost context, File apkFile);

    /** Shows the signature key dialog for one APK. */
    void showSignatureKeyDialog(ReHost context, File apk, boolean flag);

    /** Shows a signature feedback message on the host pane. */
    void showSignFeedback(ReHost context, CharSequence message);

    /** Builds the shared material alert dialog builder for signature flows. */
    MaterialAlertDialogBuilder getDialogBuilder();

    /** Shows and styles one alert dialog for the host pane. */
    void showStyledDialog(MaterialAlertDialogBuilder builder);
}
