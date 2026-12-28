package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallAnalysisPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallComparison;
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageInstallQueryPort;
import io.github.abdurazaaqmohammed.domain.settings.main.WorkingModePrefsPort;
import io.github.abdurazaaqmohammed.feature.apk.ApkInstallAnalysis;
import io.github.abdurazaaqmohammed.feature.apk.AppReinstaller;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;


import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;


/**
 * Pre-install comparison sheet.
 *
 * <p>Shown depending on the "Show installation info" setting
 * ({@link ApkInstallAnalysisPort#getInstallInfoMode}): always, only when the candidate
 * is signed by a different key than the installed copy, or never.
 *
 * <p>When the signatures differ the install itself will be refused by the
 * system, so the dialog also offers the two things a user can actually do about
 * it: install anyway (for people running Core Patch or a similar signature
 * bypass), or uninstall the existing app first, with its data preserved when
 * root makes that possible.
 */
public final class InstallInfoDialog {

    public static final String CORE_PATCH_URL =
            "https://github.com/LSPosed/CorePatch";

    private InstallInfoDialog() {
    }

    private static PackageInstallQueryPort installQuery() {
        return ServiceLocator.get().apkExtractPackageInstallQuery();
    }

    private static ApkInstallAnalysisPort installAnalysis() {
        return ServiceLocator.get().apkExtractInstallAnalysis();
    }

    /** True when the sheet should be shown for this candidate. */
    public static boolean shouldShow(Context context, ApkInstallAnalysis analysis) {
        if (analysis == null) return false;
        switch (installAnalysis().getInstallInfoMode()) {
            case ApkInstallAnalysisPort.INFO_MODE_ALWAYS:
                return true;
            case ApkInstallAnalysisPort.INFO_MODE_WHEN_SIGNATURE_DIFFERS:
                return analysis.isDifferentSigner() || isHighRiskScan(analysis)
                        || (analysis.installed && analysis.isDowngrade());
            case ApkInstallAnalysisPort.INFO_MODE_NEVER:
            default:
                return false;
        }
    }

    public static void show(Activity activity, DialogUtil dialogUtil, String appName,
                            ApkInstallAnalysis analysis, Runnable onInstall) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        View view = buildView(dialogContext, analysis, appName);

        builder.setTitle(dialogContext.getString(R.string.apk_compare_title, appName))
                .setView(view)
                .setPositiveButton(R.string.install, null)
                .setNegativeButton(android.R.string.cancel, null);
        if (needsUninstallFirst(analysis)) {
            builder.setNeutralButton(R.string.uninstall_and_install, null);
        }
        AlertDialog dialog = showDialog(builder);

        MaterialCheckBox dontShow = view.findViewWithTag("dontShow");
        MaterialCheckBox saveData = view.findViewWithTag("saveData");

        Button positiveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        boolean downgradeBlocked = analysis.installed && analysis.isDowngrade()
                && !analysis.isDifferentSigner()
                && !isPrivilegedDowngradeReady(activity);
        if (downgradeBlocked
                || (analysis.isDifferentSigner() && analysis.installed && !installQuery().canSaveAppData())) {
            // Direct install is guaranteed to be refused by the system here
            // (signature conflict, or a version downgrade requested through
            // the plain installer instead of a privileged one), so only the
            // uninstall-first path can proceed.
            positiveBtn.setEnabled(false);
            positiveBtn.setAlpha(0.5f);
        } else {
            positiveBtn.setOnClickListener(v -> {
                applyDontShowAgain(activity, dontShow);
                dialog.dismiss();
                onInstall.run();
            });
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> {
            applyDontShowAgain(activity, dontShow);
            dialog.dismiss();
        });
        if (needsUninstallFirst(analysis)) {
            boolean canSave = installQuery().canSaveAppData();
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                boolean keepData = canSave && saveData != null && saveData.isChecked();
                applyDontShowAgain(activity, dontShow);
                dialog.dismiss();
                if (keepData) {
                    if (!PrivilegeManager.Root.isRootMode(activity)) {
                        showDialog(BaseDialog.builder(activity)
                                .setTitle(R.string.install_enable_root_mode_title)
                                .setMessage(R.string.install_enable_root_mode_msg)
                                .setPositiveButton(android.R.string.ok, (d, which) -> {
                                    wmPrefs().setRootMode();
                                    uninstallThenInstall(activity, analysis, true, onInstall);
                                })
                                .setNegativeButton(android.R.string.cancel, (d, which) -> {
                                    // User declined enabling root mode; uninstall without data preservation
                                    uninstallThenInstall(activity, analysis, false, onInstall);
                                }));
                        return;
                    }
                }
                uninstallThenInstall(activity, analysis, keepData, onInstall);
            });
        }
    }

    /**
     * Whether a privileged installer could apply the downgrade. UI-thread
     * safe only: the root half uses the cached availability result because
     * {@code isRootAvailable} probes {@code su} and can block for seconds.
     * A root that has not been probed yet conservatively reads as not ready;
     * uninstall-first remains available.
     */
    private static boolean isPrivilegedDowngradeReady(Context context) {
        try {
            return installAnalysis().isPrivilegedDowngradeReady();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** True when the candidate cannot replace the installed app in place. */
    private static boolean needsUninstallFirst(ApkInstallAnalysis analysis) {
        return analysis.installed && (analysis.isDifferentSigner() || analysis.isDowngrade());
    }

    private static AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        return dialog;
    }

    private static Activity findActivity(Context context) {
        Context current = context;
        while (current != null) {
            if (current instanceof Activity activity) return activity;
            current = current instanceof android.content.ContextWrapper wrapper
                    ? wrapper.getBaseContext() : null;
        }
        return null;
    }

    private static View buildView(Context activity, ApkInstallAnalysis analysis, String appName) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 8));

        // Summary row: version comparison at a glance, always visible.
        TextView summary = new TextView(activity);
        String candidateVer = (TextUtils.isEmpty(analysis.versionName) ? "" : analysis.versionName)
                + (analysis.versionCode > 0 ? " (" + analysis.versionCode + ")" : "");
        String summaryText = analysis.summary(activity);
        if (!TextUtils.isEmpty(candidateVer) && analysis.installed) {
            summary.setText(candidateVer + "\n" + summaryText);
        } else {
            summary.setText(summaryText);
        }
        summary.setTextSize(15f);
        summary.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(summary);
        root.addView(summary, matchWrap());

        root.addView(spacer(activity, 8));

        // Compact Signature and Hash rows (one line each, clickable for details)
        root.addView(buildCompactSignatureRow(activity, analysis), matchWrap());
        root.addView(buildCompactHashRow(activity, analysis), matchWrap());

        if (needsUninstallFirst(analysis)) {
            root.addView(spacer(activity, 8));
            root.addView(buildWarningCard(activity, analysis), matchWrap());
        }

        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport scan = analysis.securityScan;
        // HIGH always gets a card when this dialog is shown; MEDIUM only in
        // ALWAYS mode (WHEN_SIGNATURE_DIFFERS adds HIGH only - see shouldShow).
        boolean showScanCard = scan != null
                && (scan.level == io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH
                || (scan.level == io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM
                && ApkInstallAnalysisPort.INFO_MODE_ALWAYS.equals(
                        installAnalysis().getInstallInfoMode())));
        if (showScanCard) {
            // The different-signer warning card above already explains that
            // reason, so the scan card omits the duplicate line for it.
            View scanCard = buildScanCard(activity, scan, analysis.isDifferentSigner());
            if (scanCard != null) {
                root.addView(spacer(activity, 8));
                root.addView(scanCard, matchWrap());
            }
        }

        root.addView(spacer(activity, 8));

        // Options on a single horizontal line
        LinearLayout optionsRow = new LinearLayout(activity);
        optionsRow.setOrientation(LinearLayout.HORIZONTAL);
        optionsRow.setGravity(Gravity.CENTER_VERTICAL);
        optionsRow.setLayoutParams(matchWrap());

        boolean canSave = needsUninstallFirst(analysis) && installQuery().canSaveAppData();
        if (canSave) {
            MaterialCheckBox saveData = MpFields.checkBox(activity,
                    activity.getString(R.string.install_save_data), true, null);
            saveData.setTag("saveData");
            saveData.setTextSize(13f);
            optionsRow.addView(saveData, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        MaterialCheckBox dontShow = MpFields.checkBox(activity,
                activity.getString(R.string.install_dont_show_again), false, null);
        dontShow.setTag("dontShow");
        dontShow.setTextSize(13f);
        if (canSave) {
            optionsRow.addView(dontShow, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            optionsRow.addView(dontShow, matchWrap());
        }
        root.addView(optionsRow);

        scroll.addView(root);
        return scroll;
    }

    private static View buildCompactSignatureRow(Context activity, ApkInstallAnalysis analysis) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(activity, 3), 0, dp(activity, 3));

        TextView label = new TextView(activity);
        label.setText(activity.getString(R.string.signature) + ": ");
        label.setTextSize(14f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(label);
        row.addView(label);

        boolean isDiff = analysis.isDifferentSigner();
        TextView status = new TextView(activity);
        status.setText(isDiff ? R.string.signature_different : R.string.signature_identical);
        status.setTextSize(14f);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(status);
        status.setTextColor(isDiff ? 0xFFE53935 : 0xFF43A047);
        status.setClickable(true);
        status.setFocusable(true);
        TypedValue tv = new TypedValue();
        try {
            activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            status.setBackgroundResource(tv.resourceId);
        } catch (Exception ignored) {}
        status.setPadding(dp(activity, 4), dp(activity, 2), dp(activity, 4), dp(activity, 2));
        status.setOnClickListener(v -> showSignatureDetailsDialog(activity, analysis));
        row.addView(status);

        int sigStatus = analysis.candidateSignatureStatus;
        if (sigStatus == ApkInstallComparison.SIG_STATUS_VERIFIED || sigStatus == ApkInstallComparison.SIG_STATUS_INVALID) {
            boolean isVer = sigStatus == ApkInstallComparison.SIG_STATUS_VERIFIED;
            TextView verText = new TextView(activity);
            verText.setText(" (" + activity.getString(isVer ? R.string.sig_status_verified : R.string.sig_status_failed) + ")");
            verText.setTextSize(13f);
            verText.setTypeface(Typeface.DEFAULT_BOLD);
            AppFont.applyTo(verText);
            verText.setTextColor(isVer ? 0xFF43A047 : 0xFFE53935);
            verText.setPadding(0, dp(activity, 2), dp(activity, 4), dp(activity, 2));
            row.addView(verText);
        }

        return row;
    }

    private static View buildCompactHashRow(Context activity, ApkInstallAnalysis analysis) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(activity, 3), 0, dp(activity, 3));

        TextView label = new TextView(activity);
        label.setText("Hash: ");
        label.setTextSize(14f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(label);
        row.addView(label);

        boolean same = analysis.sameBytes;
        TextView status = new TextView(activity);
        status.setText(same ? R.string.apk_compare_same_file : R.string.apk_compare_different_file);
        status.setTextSize(14f);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(status);
        status.setTextColor(same ? 0xFF43A047 : 0xFFE53935);
        status.setClickable(true);
        status.setFocusable(true);
        TypedValue tv = new TypedValue();
        try {
            activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            status.setBackgroundResource(tv.resourceId);
        } catch (Exception ignored) {}
        status.setPadding(dp(activity, 4), dp(activity, 2), dp(activity, 4), dp(activity, 2));
        status.setOnClickListener(v -> showHashDetailsDialog(activity, analysis));
        row.addView(status);

        return row;
    }

    private static void showSignatureDetailsDialog(Context activity, ApkInstallAnalysis analysis) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        ScrollView scroll = new ScrollView(dialogContext);
        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 16);
        content.setPadding(pad, pad, pad, pad);

        TextView candidateTitle = new TextView(dialogContext);
        candidateTitle.setText(dialogContext.getString(R.string.apk_compare_title_candidate));
        candidateTitle.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(candidateTitle);
        candidateTitle.setTextSize(14f);
        candidateTitle.setTextColor(colorPrimary(dialogContext));
        content.addView(candidateTitle);

        addRow(content, activity.getString(R.string.sig_owner),
                TextUtils.isEmpty(analysis.signerSubject) ? activity.getString(android.R.string.unknownName) : analysis.signerSubject);
        addRow(content, activity.getString(R.string.cert_sha256),
                analysis.signerCertSha256 == null ? activity.getString(android.R.string.unknownName) : analysis.signerCertSha256);

        content.addView(spacer(activity, 12));

        TextView installedTitle = new TextView(dialogContext);
        installedTitle.setText(dialogContext.getString(R.string.apk_compare_title_installed));
        installedTitle.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(installedTitle);
        installedTitle.setTextSize(14f);
        installedTitle.setTextColor(colorPrimary(dialogContext));
        content.addView(installedTitle);

        if (analysis.installed) {
            addRow(content, activity.getString(R.string.sig_owner),
                    TextUtils.isEmpty(analysis.installedSignerSubject) ? activity.getString(android.R.string.unknownName) : analysis.installedSignerSubject);
            addRow(content, activity.getString(R.string.cert_sha256),
                    analysis.installedSignerCertSha256 == null ? activity.getString(android.R.string.unknownName) : analysis.installedSignerCertSha256);
        } else {
            TextView notInst = new TextView(dialogContext);
            notInst.setText(R.string.apk_compare_new_install);
            AppFont.applyTo(notInst);
            notInst.setTextSize(13f);
            content.addView(notInst);
        }

        scroll.addView(content);
        showDialog(builder
                .setTitle(R.string.install_info_signature)
                .setView(scroll)
                .setPositiveButton(R.string.close, null));
    }

    private static void showHashDetailsDialog(Context activity, ApkInstallAnalysis analysis) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        ScrollView scroll = new ScrollView(dialogContext);
        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 16);
        content.setPadding(pad, pad, pad, pad);

        TextView candidateTitle = new TextView(dialogContext);
        candidateTitle.setText(dialogContext.getString(R.string.apk_compare_title_candidate));
        candidateTitle.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(candidateTitle);
        candidateTitle.setTextSize(14f);
        candidateTitle.setTextColor(colorPrimary(dialogContext));
        content.addView(candidateTitle);

        addRow(content, activity.getString(R.string.apk_compare_sha256_label),
                TextUtils.isEmpty(analysis.checksum) ? activity.getString(android.R.string.unknownName) : analysis.checksum);

        content.addView(spacer(activity, 12));

        TextView installedTitle = new TextView(dialogContext);
        installedTitle.setText(dialogContext.getString(R.string.apk_compare_title_installed));
        installedTitle.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(installedTitle);
        installedTitle.setTextSize(14f);
        installedTitle.setTextColor(colorPrimary(dialogContext));
        content.addView(installedTitle);

        if (analysis.installed && !TextUtils.isEmpty(analysis.installedChecksum)) {
            addRow(content, activity.getString(R.string.apk_compare_installed_label), analysis.installedChecksum);
        } else {
            TextView notInst = new TextView(dialogContext);
            notInst.setText(R.string.apk_compare_new_install);
            AppFont.applyTo(notInst);
            notInst.setTextSize(13f);
            content.addView(notInst);
        }

        scroll.addView(content);
        showDialog(builder
                .setTitle(R.string.install_info_hashes)
                .setView(scroll)
                .setPositiveButton(R.string.close, null)
                .setNegativeButton(android.R.string.copy, (d, w) -> {
                    String textToCopy = "Candidate SHA-256: " + analysis.checksum +
                            (analysis.installed ? "\nInstalled SHA-256: " + analysis.installedChecksum : "");
                    CopyUtil.copyToClipboard(activity, textToCopy);
                }));
    }

    private static boolean isHighRiskScan(ApkInstallAnalysis analysis) {
        return analysis.securityScan != null
                && analysis.securityScan.level == io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH;
    }

    private static View buildScanCard(Context activity, io.github.abdurazaaqmohammed.re.apk.SecurityScanReport scan,
                                      boolean omitDifferentSigner) {
        List<String> lines = new ArrayList<>();
        for (io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Reason reason : scan.reasons) {
            if (omitDifferentSigner
                    && reason.code == io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.ReasonCode.DIFFERENT_SIGNER) {
                continue;
            }
            lines.add(scanReasonText(activity, reason));
        }
        // Nothing left to say (e.g. the only reason was the different signer
        // already covered by the warning card): a title-only card adds noise.
        if (lines.isEmpty()) return null;

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 8));

        TextView title = new TextView(activity);
        title.setText(scan.level == io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH
                ? R.string.install_security_scan_high_title
                : R.string.install_security_scan);
        title.setTextColor(errorColor(activity));
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(13f);
        AppFont.applyTo(title);
        content.addView(title, matchWrap());

        for (String lineText : lines) {
            TextView line = new TextView(activity);
            line.setText("• " + lineText);
            line.setTextColor(errorColor(activity));
            line.setTextSize(12f);
            AppFont.applyTo(line);
            content.addView(line, matchWrap());
        }

        MaterialCardView card = new MaterialCardView(activity);
        card.addView(content);
        return card;
    }

    private static String scanReasonText(Context activity, io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Reason reason) {
        switch (reason.code) {
            case UNSIGNED:
                return activity.getString(R.string.install_security_scan_unsigned);
            case INVALID_SIGNATURE:
                return activity.getString(R.string.install_security_scan_invalid);
            case UNVERIFIED_SIGNATURE:
                return activity.getString(R.string.install_security_scan_unverified);
            case DIFFERENT_SIGNER:
                return activity.getString(R.string.install_security_scan_different_signer);
            case DEBUG_CERT:
                return activity.getString(R.string.install_security_scan_debug_cert);
            case V1_ONLY:
                return activity.getString(R.string.install_security_scan_v1_only);
            case PACKER:
                return activity.getString(R.string.install_security_scan_packer,
                        TextUtils.join(", ", reason.names));
            case HIGH_PERMISSIONS:
                return activity.getResources().getQuantityString(
                        R.plurals.install_security_scan_high_perms, reason.count, reason.count);
            case MEDIUM_PERMISSIONS:
                return activity.getResources().getQuantityString(
                        R.plurals.install_security_scan_med_perms, reason.count, reason.count);
            default:
                return "";
        }
    }

    private static View buildWarningCard(Context activity, ApkInstallAnalysis analysis) {
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 8));

        TextView warning = new TextView(activity);
        warning.setText(analysis.isDifferentSigner()
                ? activity.getString(R.string.apk_compare_signature_warning)
                : activity.getString(R.string.apk_compare_downgrade_warning));
        warning.setTextColor(errorColor(activity));
        AppFont.applyTo(warning);
        warning.setTextSize(13f);
        content.addView(warning, matchWrap());

        TextView corePatch = new TextView(activity);
        corePatch.setText(R.string.install_core_patch);
        corePatch.setTextColor(colorPrimary(activity));
        corePatch.setTextSize(13f);
        corePatch.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(corePatch);
        corePatch.setClickable(true);
        corePatch.setFocusable(true);
        corePatch.setMinimumHeight(dp(activity, 48));
        corePatch.setGravity(Gravity.CENTER_VERTICAL);
        corePatch.setPadding(0, dp(activity, 4), 0, dp(activity, 4));
        corePatch.setOnClickListener(v -> openCorePatch(findActivity(activity)));
        content.addView(corePatch, matchWrap());

        boolean canSave = analysis.installed && installQuery().canSaveAppData();
        TextView uninstallNote = new TextView(activity);
        uninstallNote.setText(canSave
                ? activity.getString(R.string.install_uninstall_note_root)
                : activity.getString(R.string.install_uninstall_note_no_data));
        AppFont.applyTo(uninstallNote);
        uninstallNote.setTextSize(12f);
        uninstallNote.setAlpha(0.8f);
        content.addView(uninstallNote, matchWrap());

        MaterialCardView card = new MaterialCardView(activity);
        card.addView(content);
        return card;
    }

    private static void addRow(LinearLayout parent, String label, String value) {
        Context context = parent.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dp(context, 3), 0, dp(context, 3));
        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(13f);
        labelView.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(labelView);
        int minWidth = dp(context, 130);
        labelView.setMinWidth(minWidth);
        row.addView(labelView, new LinearLayout.LayoutParams(minWidth, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView valueView = new TextView(context);
        valueView.setText(TextUtils.isEmpty(value) ? "—" : value);
        AppFont.applyTo(valueView);
        valueView.setTextSize(13f);
        valueView.setTextIsSelectable(true);
        row.addView(valueView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row, matchWrap());
    }

    private static View spacer(Context context, int dpHeight) {
        View v = new View(context);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, dpHeight)));
        return v;
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static void applyDontShowAgain(Context context, MaterialCheckBox dontShow) {
        if (dontShow != null && dontShow.isChecked()) {
            installAnalysis().setInstallInfoMode(ApkInstallAnalysisPort.INFO_MODE_NEVER);
        }
    }

    private static void openCorePatch(Activity activity) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(CORE_PATCH_URL));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/LSPosed/CorePatch")));
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Backs the app's data up (root only), removes the package, installs the
     * candidate and restores the data. The backup is always cleaned up.
     */
    private static void uninstallThenInstall(Activity activity, ApkInstallAnalysis analysis,
                                             boolean keepData, Runnable onInstall) {
        String pkg = analysis.packageName;
        if (pkg == null) {
            onInstall.run();
            return;
        }
        AppExecutors.io().execute(() -> {
            String backup = null;
            String dataOwner = null;
            if (keepData) {
                dataOwner = installQuery().readAppDataOwner(pkg);
                try {
                    backup = installQuery().backupAppData(pkg);
                } catch (Exception e) {
                    // Check if root was available or if failure was due to technical error
                    boolean rootAvail = installQuery().canSaveAppData();
                    final String msg;
                    if (!rootAvail) {
                        msg = activity.getString(R.string.install_save_data_failed);
                    } else {
                        String reason = Exceptions.briefMessage(e);
                        msg = activity.getString(R.string.install_backup_failed, reason);
                    }
                    AppExecutors.runOnUiIfAlive(activity, () -> new ErrorUtil(activity).showError(new Exception(msg, e)));
                    return;
                }
            }
            final String archive = backup;
            final String owner = dataOwner;
            AppExecutors.runOnUiIfAlive(activity, () -> AppReinstaller.uninstall(activity, pkg, () -> {
                onInstall.run();
                if (archive == null) return;
                AppExecutors.io().execute(() -> {
                    // Give the package manager a moment to finish removing the
                    // old data directory before putting the archive back.
                    try {
                        Thread.sleep(1200);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    try {
                        installQuery().restoreAppData(pkg, archive, owner);
                    } catch (Exception e) {
                        String reason = Exceptions.briefMessage(e);
                        String restoreMsg = activity.getString(R.string.install_restore_failed, reason);
                        AppExecutors.runOnUiIfAlive(activity, () -> new ErrorUtil(activity).showError(new Exception(restoreMsg, e)));
                    } finally {
                        installQuery().deleteAppDataBackup(archive);
                    }
                });
            }));
        });
    }

    private static String shortHash(String full) {
        if (full == null) return "—";
        String flat = full.replace(":", "");
        return flat.length() <= 24 ? flat : flat.substring(0, 24) + "…";
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static int colorPrimary(Context context) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(
                androidx.appcompat.R.attr.colorPrimary, value, true)) {
            if (value.resourceId != 0) return ContextCompat.getColor(context, value.resourceId);
            if (value.data != 0) return value.data;
        }
        return 0xFF6750A4;
    }

    /** Material colourError when the theme defines it, red otherwise. */
    private static int errorColor(Context context) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.colorError, value, true)) {
            if (value.resourceId != 0) return ContextCompat.getColor(context, value.resourceId);
            if (value.data != 0) return value.data;
        }
        return 0xFFB3261E;
    }

    /** Working-mode port from the composition root. */
    private static WorkingModePrefsPort wmPrefs() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().workingModePrefs();
    }
}
