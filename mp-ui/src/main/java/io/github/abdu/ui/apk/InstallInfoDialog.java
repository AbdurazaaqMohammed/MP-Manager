package io.github.abdu.ui.apk;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkExtract;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.apk.extract.ApkInstallAnalysisPort;
import io.github.abdu.domain.apk.extract.PackageInstallQueryPort;
import io.github.abdu.privilege.api.WorkingModePrefsPort;
import io.github.abdu.ui.apk.ApkInstallAnalysis;
import io.github.abdu.feature.apk.AppReinstaller;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.re.api.ApkInspectionApi;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;


import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.Button;


import androidx.appcompat.app.AlertDialog;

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

    static PackageInstallQueryPort installQuery() {
        return UiPortsApkExtract.apkExtractPackageInstallQuery();
    }

    static ApkInstallAnalysisPort installAnalysis() {
        return UiPortsApkExtract.apkExtractInstallAnalysis();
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
        View view = InstallInfoDialogViews.buildView(dialogContext, analysis, appName);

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
    static boolean needsUninstallFirst(ApkInstallAnalysis analysis) {
        return analysis.installed && (analysis.isDifferentSigner() || analysis.isDowngrade());
    }

    static AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        return DialogUtil.showStyled(builder);
    }

    /** Finds the hosting activity by unwrapping context wrappers. */
    public static Activity findActivity(Context context) {
        Context current = context;
        while (current != null) {
            if (current instanceof Activity activity) return activity;
            current = current instanceof android.content.ContextWrapper wrapper
                    ? wrapper.getBaseContext() : null;
        }
        return null;
    }



    private static boolean isHighRiskScan(ApkInstallAnalysis analysis) {
        return analysis.securityScan != null && analysis.securityScan.level == ApkInspectionApi.Level.HIGH;
    }



    private static void applyDontShowAgain(Context context, MaterialCheckBox dontShow) {
        if (dontShow != null && dontShow.isChecked()) {
            installAnalysis().setInstallInfoMode(ApkInstallAnalysisPort.INFO_MODE_NEVER);
        }
    }

    /** Package-visible for InstallInfoDialogViews. */
    static void openCorePatch(Activity activity) {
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



    /** Working-mode port from the composition root. */
    private static WorkingModePrefsPort wmPrefs() {
        return UiPortsPrefs.workingModePrefs();
    }

    /** Material colourError when the theme defines it, red otherwise. */
    static int errorColor(Context context) {
        return InstallInfoDialogViews.errorColor(context);
    }
}
