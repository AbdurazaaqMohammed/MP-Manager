package io.github.abdu.ui.apk;

// View builders extracted from InstallInfoDialog. They build the comparison
// sheet content, detail dialogs, cards and small layout helpers.

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.apk.extract.ApkInstallAnalysisPort;
import io.github.abdu.domain.apk.extract.ApkInstallComparison;
import io.github.abdu.re.api.ApkInspectionApi;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.CopyUtil;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import androidx.core.content.ContextCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

final class InstallInfoDialogViews {

    private InstallInfoDialogViews() {
    }

    static View buildView(Context activity, ApkInstallAnalysis analysis, String appName) {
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
        AppFont.bold(summary);
        AppFont.applyTo(summary);
        root.addView(summary, matchWrap());

        root.addView(spacer(activity, 8));

        // Compact Signature and Hash rows (one line each, clickable for details)
        root.addView(buildCompactSignatureRow(activity, analysis), matchWrap());
        root.addView(buildCompactHashRow(activity, analysis), matchWrap());

        if (InstallInfoDialog.needsUninstallFirst(analysis)) {
            root.addView(spacer(activity, 8));
            root.addView(buildWarningCard(activity, analysis), matchWrap());
        }

        ApkInspectionApi.SecurityScan scan = analysis.securityScan;
        // HIGH always gets a card when this dialog is shown; MEDIUM only in
        // ALWAYS mode (WHEN_SIGNATURE_DIFFERS adds HIGH only - see shouldShow).
        boolean showScanCard = scan != null
                && (scan.level == ApkInspectionApi.Level.HIGH
                || (scan.level == ApkInspectionApi.Level.MEDIUM
                && ApkInstallAnalysisPort.INFO_MODE_ALWAYS.equals(
                        InstallInfoDialog.installAnalysis().getInstallInfoMode())));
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

        boolean canSave = InstallInfoDialog.needsUninstallFirst(analysis)
                && InstallInfoDialog.installQuery().canSaveAppData();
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

    static View buildCompactSignatureRow(Context activity, ApkInstallAnalysis analysis) {
        boolean isDiff = analysis.isDifferentSigner();
        LinearLayout row = buildCompactStatusRow(activity,
                activity.getString(R.string.signature) + ": ", !isDiff,
                R.string.signature_identical, R.string.signature_different,
                v -> showSignatureDetailsDialog(activity, analysis));

        int sigStatus = analysis.candidateSignatureStatus;
        if (sigStatus == ApkInstallComparison.SIG_STATUS_VERIFIED || sigStatus == ApkInstallComparison.SIG_STATUS_INVALID) {
            boolean isVer = sigStatus == ApkInstallComparison.SIG_STATUS_VERIFIED;
            TextView verText = new TextView(activity);
            verText.setText(" (" + activity.getString(isVer ? R.string.sig_status_verified : R.string.sig_status_failed) + ")");
            verText.setTextSize(13f);
            AppFont.bold(verText);
            AppFont.applyTo(verText);
            verText.setTextColor(isVer ? 0xFF43A047 : 0xFFE53935);
            verText.setPadding(0, dp(activity, 2), dp(activity, 4), dp(activity, 2));
            row.addView(verText);
        }

        return row;
    }

    static View buildCompactHashRow(Context activity, ApkInstallAnalysis analysis) {
        boolean same = analysis.sameBytes;
        return buildCompactStatusRow(activity, "Hash: ", same,
                R.string.apk_compare_same_file, R.string.apk_compare_different_file,
                v -> showHashDetailsDialog(activity, analysis));
    }

    /** Shared compact status row: bold label plus a clickable colored status. */
    static LinearLayout buildCompactStatusRow(Context activity, String labelText, boolean ok,
                                                      int okRes, int badRes, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(activity, 3), 0, dp(activity, 3));

        TextView label = new TextView(activity);
        label.setText(labelText);
        label.setTextSize(14f);
        AppFont.bold(label);
        AppFont.applyTo(label);
        row.addView(label);

        TextView status = new TextView(activity);
        status.setText(ok ? okRes : badRes);
        status.setTextSize(14f);
        AppFont.bold(status);
        AppFont.applyTo(status);
        status.setTextColor(ok ? 0xFF43A047 : 0xFFE53935);
        status.setClickable(true);
        status.setFocusable(true);
        TypedValue tv = new TypedValue();
        try {
            activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            status.setBackgroundResource(tv.resourceId);
        } catch (Exception ignored) {}
        status.setPadding(dp(activity, 4), dp(activity, 2), dp(activity, 4), dp(activity, 2));
        status.setOnClickListener(onClick);
        row.addView(status);

        return row;
    }

    static void showCompareDetails(Context activity, ApkInstallAnalysis analysis,
            int titleRes, boolean installedPresent, boolean copyable,
            Consumer<LinearLayout> candidateRows, Consumer<LinearLayout> installedRows) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        ScrollView scroll = new ScrollView(dialogContext);
        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 16);
        content.setPadding(pad, pad, pad, pad);

        TextView candidateTitle = new TextView(dialogContext);
        candidateTitle.setText(dialogContext.getString(R.string.apk_compare_title_candidate));
        AppFont.bold(candidateTitle);
        AppFont.applyTo(candidateTitle);
        candidateTitle.setTextSize(14f);
        candidateTitle.setTextColor(colorPrimary(dialogContext));
        content.addView(candidateTitle);

        candidateRows.accept(content);

        content.addView(spacer(activity, 12));

        TextView installedTitle = new TextView(dialogContext);
        installedTitle.setText(dialogContext.getString(R.string.apk_compare_title_installed));
        AppFont.bold(installedTitle);
        AppFont.applyTo(installedTitle);
        installedTitle.setTextSize(14f);
        installedTitle.setTextColor(colorPrimary(dialogContext));
        content.addView(installedTitle);

        if (installedPresent) {
            installedRows.accept(content);
        } else {
            TextView notInst = new TextView(dialogContext);
            notInst.setText(R.string.apk_compare_new_install);
            AppFont.applyTo(notInst);
            notInst.setTextSize(13f);
            content.addView(notInst);
        }

        scroll.addView(content);
        MaterialAlertDialogBuilder filled = builder
                .setTitle(titleRes)
                .setView(scroll)
                .setPositiveButton(R.string.close, null);
        if (copyable) {
            filled.setNegativeButton(android.R.string.copy, (d, w) -> {
                String textToCopy = "Candidate SHA-256: " + analysis.checksum +
                        (analysis.installed ? "\nInstalled SHA-256: " + analysis.installedChecksum : "");
                CopyUtil.copyToClipboard(activity, textToCopy);
            });
        }
        InstallInfoDialog.showDialog(filled);
    }

    static void showSignatureDetailsDialog(Context activity, ApkInstallAnalysis analysis) {
        showCompareDetails(activity, analysis, R.string.install_info_signature, analysis.installed, false,
                content -> {
                    addRow(content, activity.getString(R.string.sig_owner),
                            TextUtils.isEmpty(analysis.signerSubject) ? activity.getString(android.R.string.unknownName) : analysis.signerSubject);
                    addRow(content, activity.getString(R.string.cert_sha256),
                            analysis.signerCertSha256 == null ? activity.getString(android.R.string.unknownName) : analysis.signerCertSha256);
                },
                content -> {
                    addRow(content, activity.getString(R.string.sig_owner),
                            TextUtils.isEmpty(analysis.installedSignerSubject) ? activity.getString(android.R.string.unknownName) : analysis.installedSignerSubject);
                    addRow(content, activity.getString(R.string.cert_sha256),
                            analysis.installedSignerCertSha256 == null ? activity.getString(android.R.string.unknownName) : analysis.installedSignerCertSha256);
                });
    }

    static void showHashDetailsDialog(Context activity, ApkInstallAnalysis analysis) {
        showCompareDetails(activity, analysis, R.string.install_info_hashes,
                analysis.installed && !TextUtils.isEmpty(analysis.installedChecksum), true,
                content -> addRow(content, activity.getString(R.string.apk_compare_sha256_label),
                        TextUtils.isEmpty(analysis.checksum) ? activity.getString(android.R.string.unknownName) : analysis.checksum),
                content -> addRow(content, activity.getString(R.string.apk_compare_installed_label), analysis.installedChecksum));
    }

    static View buildScanCard(Context activity, ApkInspectionApi.SecurityScan scan,
                                      boolean omitDifferentSigner) {
        List<String> lines = new ArrayList<>();
        for (ApkInspectionApi.ScanReason reason : scan.reasons) {
            if (omitDifferentSigner && reason.code == ApkInspectionApi.ReasonCode.DIFFERENT_SIGNER) {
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
        title.setText(scan.level == ApkInspectionApi.Level.HIGH
                ? R.string.install_security_scan_high_title
                : R.string.install_security_scan);
        title.setTextColor(errorColor(activity));
        AppFont.bold(title);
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

    static String scanReasonText(Context activity, ApkInspectionApi.ScanReason reason) {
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

    static View buildWarningCard(Context activity, ApkInstallAnalysis analysis) {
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
        AppFont.bold(corePatch);
        AppFont.applyTo(corePatch);
        corePatch.setClickable(true);
        corePatch.setFocusable(true);
        corePatch.setMinimumHeight(dp(activity, 48));
        corePatch.setGravity(Gravity.CENTER_VERTICAL);
        corePatch.setPadding(0, dp(activity, 4), 0, dp(activity, 4));
        corePatch.setOnClickListener(v -> InstallInfoDialog.openCorePatch(InstallInfoDialog.findActivity(activity)));
        content.addView(corePatch, matchWrap());

        boolean canSave = analysis.installed && InstallInfoDialog.installQuery().canSaveAppData();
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

    static void addRow(LinearLayout parent, String label, String value) {
        Context context = parent.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dp(context, 3), 0, dp(context, 3));
        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(13f);
        AppFont.bold(labelView);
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

    static View spacer(Context context, int dpHeight) {
        View v = new View(context);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, dpHeight)));
        return v;
    }

    static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static int colorPrimary(Context context) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(
                androidx.appcompat.R.attr.colorPrimary, value, true)) {
            if (value.resourceId != 0) return ContextCompat.getColor(context, value.resourceId);
            if (value.data != 0) return value.data;
        }
        return 0xFF6750A4;
    }

    /** Material colourError when the theme defines it, red otherwise. */
    static int errorColor(Context context) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.colorError, value, true)) {
            if (value.resourceId != 0) return ContextCompat.getColor(context, value.resourceId);
            if (value.data != 0) return value.data;
        }
        return 0xFFB3261E;
    }
}