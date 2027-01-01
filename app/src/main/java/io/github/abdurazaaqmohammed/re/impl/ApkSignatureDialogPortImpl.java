package io.github.abdurazaaqmohammed.re.impl;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.re.api.ApkSignatureDialogPort;
import io.github.abdurazaaqmohammed.re.api.ReHost;

import java.io.File;

/**
 * Delegates each signature dialog launch to the app bind target. The pane
 * dialog helper passes opaquely so this file stays free of ui imports.
 */
public class ApkSignatureDialogPortImpl implements ApkSignatureDialogPort {

    private final Object paneDialogs;

    /** Creates the port bound to one host pane's dialog helper. */
    public ApkSignatureDialogPortImpl(Object paneDialogs) {
        this.paneDialogs = paneDialogs;
    }

    @Override
    public void showSignatureInfo(ReHost context, File apkFile) {
        ReAppBinds.invoke("signShowSignatureInfo", context, paneDialogs, apkFile);
    }

    @Override
    public void showSignatureKeyDialog(ReHost context, File apk, boolean flag) {
        ReAppBinds.invoke("signShowSignatureKeyDialog", context, paneDialogs, apk, flag);
    }

    @Override
    public void showSignFeedback(ReHost context, CharSequence message) {
        ReAppBinds.invoke("signShowFeedback", context, message);
    }

    @Override
    public MaterialAlertDialogBuilder getDialogBuilder() {
        return (MaterialAlertDialogBuilder) ReAppBinds.invoke("signDialogBuilder", paneDialogs);
    }

    @Override
    public void showStyledDialog(MaterialAlertDialogBuilder builder) {
        ReAppBinds.invoke("signStyledDialog", paneDialogs, builder);
    }
}
