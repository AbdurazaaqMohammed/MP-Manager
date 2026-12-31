package io.github.abdurazaaqmohammed.re.impl;


import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.ApkSignatureDialogPort;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.ui.apk.SignatureInfoDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;

import java.io.File;

/** Delegates each signature dialog launch to its engine class. */
public class ApkSignatureDialogPortImpl implements ApkSignatureDialogPort {

    private final DialogUtil dialogUtil;

    /** Creates the port bound to one host pane's dialog util. */
    public ApkSignatureDialogPortImpl(DialogUtil dialogUtil) {
        this.dialogUtil = dialogUtil;
    }

    @Override
    public void showSignatureInfo(ReHost context, File apkFile) {
        SignatureInfoDialog.show((androidx.appcompat.app.AppCompatActivity) context.context(), dialogUtil, apkFile);
    }

    @Override
    public void showSignatureKeyDialog(ReHost context, File apk, boolean flag) {
        SignatureKeyDialog.show((androidx.appcompat.app.AppCompatActivity) context.context(), apk, flag);
    }

    @Override
    public void showSignFeedback(ReHost context, CharSequence message) {
        android.app.Activity activity = (android.app.Activity) context.context();
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    @Override
    public MaterialAlertDialogBuilder getDialogBuilder() {
        return dialogUtil.getDialogBuilder();
    }

    @Override
    public void showStyledDialog(MaterialAlertDialogBuilder builder) {
        dialogUtil.styleAlertDialog(builder.show());
    }
}
