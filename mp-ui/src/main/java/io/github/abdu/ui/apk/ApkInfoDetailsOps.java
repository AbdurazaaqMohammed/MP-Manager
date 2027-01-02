package io.github.abdu.ui.apk;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdu.app.UiPortsApkTools;
import io.github.abdu.feature.apk.ApkInfoLoader;
import io.github.abdu.feature.apk.ApkInfoUtil;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.CopyUtil;
import io.github.abdu.ui.main.FileIconLoader;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;
import java.util.List;

// ApkInfoDialogs APK info dialog. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoDetailsOps {

    public static void showApkInfoDialog(ApkInfoDialogs host, File file, String fileName) {
        showApkInfoDialog(host, file, fileName, false);
    }

    @SuppressLint("RequestInstallPackagesPolicy")
    public static void showApkInfoDialog(ApkInfoDialogs host, File file, String fileName, boolean isApksSplit) {
        String filePath = file.getPath();
        MaterialAlertDialogBuilder adBuilder = host.dialogUtil.getDialogBuilder();
        View display = BaseDialog.inflate(adBuilder.getContext(), R.layout.dialog_apk_info);
        ImageView apkIcon = display.findViewById(R.id.apkIcon);
        TextView apkTitle = display.findViewById(R.id.apkTitle);
        TextView apkVersionName = display.findViewById(R.id.apkVersionName);
        TextView verCode = display.findViewById(R.id.verCode);
        TextView pkgName = display.findViewById(R.id.pkgName);
        TextView signaturesInApk = display.findViewById(R.id.signaturesInApk);
        TextView protectedDisplay = display.findViewById(R.id.protectedDisplay);
        TextView fileSize = display.findViewById(R.id.fileSize);
        TextView apkTargetSdk = display.findViewById(R.id.apkTargetSdk);
        TextView apkMinSdk = display.findViewById(R.id.apkMinSdk);
        TextView apkInstalled = display.findViewById(R.id.apkInstalled);
        apkIcon.setImageDrawable(FileIconLoader.getCachedApkIcon());
        apkTitle.setText(R.string.loading);
        apkVersionName.setText(R.string.loading);
        verCode.setText(R.string.loading);
        pkgName.setText(R.string.loading);
        signaturesInApk.setText(R.string.loading);
        protectedDisplay.setText(R.string.loading);

        adBuilder.setView(display);

        AlertDialog ad = adBuilder.create();
        ApkInfoPermissionOps.setupPermissionsSection(host, display, ad, filePath);

        MaterialButton moreBtn = display.findViewById(R.id.apkDialogMore);
        MaterialButton installBtn = display.findViewById(R.id.apkDialogInstall);
        MaterialButton viewBtn = display.findViewById(R.id.apkDialogView);
        moreBtn.setOnClickListener(v -> {
            ad.dismiss();
            ApkInfoMoreMenuDialogOps.showApkMoreDialog(host, file, fileName, filePath, host.pane1);
        });
        installBtn.setOnClickListener(v -> {
            ad.dismiss();
            InstallUtil.installApkWithDialog(host.context, file);
        });
        viewBtn.setOnClickListener(v -> {
            ad.dismiss();
            openZipFile(host, file);
        });

        host.dialogUtil.styleAlertDialog(ad);
        LinearLayout rootInfoSection = display.findViewById(R.id.rootInfoSection);
        LinearLayout rootInfoHeader = display.findViewById(R.id.rootInfoHeader);
        ImageView rootInfoChevron = display.findViewById(R.id.rootInfoChevron);
        LinearLayout rootInfoContent = display.findViewById(R.id.rootInfoContent);
        final boolean[] rootInfoLoaded = {false};

        boolean elevatedFileOps = PrivilegeManager.Files.fileOpsOn(host.context);
        if (elevatedFileOps) {
            rootInfoSection.setVisibility(View.VISIBLE);
            rootInfoHeader.setOnClickListener(v -> {
                if (rootInfoContent.getVisibility() == View.VISIBLE) {
                    rootInfoContent.setVisibility(View.GONE);
                    rootInfoChevron.animate().rotation(0f).start();
                    return;
                }
                rootInfoContent.setVisibility(View.VISIBLE);
                rootInfoChevron.animate().rotation(180f).start();
                if (rootInfoLoaded[0]) return;
                rootInfoLoaded[0] = true;
                rootInfoContent.removeAllViews();
                TextView loading = new TextView(host.context);
                loading.setText(R.string.loading);
                loading.setTextSize(12);
                loading.setPadding(0, ApkInfoRootInfoOps.dp(host, 4), 0, ApkInfoRootInfoOps.dp(host, 4));
                rootInfoContent.addView(loading);
                AppExecutors.io().execute(() -> {
                    // Capture the package name on the UI thread first — posting
                    // then sleeping races the APK-info loader below that fills
                    // pkgName, so the old code read "" and bailed out early.
                    final String[] pkgHolder = new String[1];
                    try {
                        AppExecutors.runOnUiIfAlive(host.context, () -> {
                            CharSequence t = pkgName.getText();
                            String s = t == null ? "" : t.toString().trim();
                            // Wait until the APK-info loader fills pkgName
                            // (it starts as R.string.loading) instead of
                            // giving up with "No root info available".
                            if (!s.isEmpty()
                                    && !s.equals(host.context.getString(R.string.loading))) {
                                synchronized (pkgHolder) {
                                    pkgHolder[0] = s;
                                    pkgHolder.notifyAll();
                                }
                            }
                        });
                    } catch (Exception ignored) {}
                    String pkgNameStr = null;
                    for (int i = 0; i < 100; i++) {
                        synchronized (pkgHolder) {
                            if (pkgHolder[0] != null) break;
                            try { pkgHolder.wait(100); } catch (InterruptedException ignored) {}
                            if (pkgHolder[0] != null) break;
                        }
                        if (host.context.isFinishing() || host.context.isDestroyed()) break;
                        try {
                            java.util.concurrent.CountDownLatch uiLatch = new java.util.concurrent.CountDownLatch(1);
                            java.util.concurrent.atomic.AtomicReference<String> retry = new java.util.concurrent.atomic.AtomicReference<>();
                            AppExecutors.runOnUiIfAlive(host.context, () -> {
                                try {
                                    CharSequence t = pkgName.getText(); String s = t == null ? "" : t.toString().trim();
                                    if (!s.isEmpty() && !s.equals(host.context.getString(R.string.loading))) retry.set(s);
                                } finally { uiLatch.countDown(); }
                            });
                            try { uiLatch.await(60, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) {}
                            if (retry.get() != null) { synchronized (pkgHolder) { pkgHolder[0] = retry.get(); } break; }
                        } catch (Exception ignored) {}
                    }
                    synchronized (pkgHolder) { pkgNameStr = pkgHolder[0]; }
                    // Fall back to parsing the APK itself so root info still
                    // loads even if the main APK-info thread hasn't finished.
                    if (TextUtils.isEmpty(pkgNameStr)) {
                        try {
                            PackageInfo pi = host.context.getPackageManager()
                                    .getPackageArchiveInfo(filePath, 0);
                            if (pi != null) pkgNameStr = pi.packageName;
                        } catch (Exception ignored) {}
                    }
                    if (TextUtils.isEmpty(pkgNameStr)) {
                        AppExecutors.runOnUiIfAlive(host.context, () -> {
                            rootInfoContent.removeAllViews();
                            TextView empty = new TextView(host.context);
                            empty.setText(R.string.no_root_info_available);
                            empty.setTextSize(12);
                            empty.setPadding(0, ApkInfoRootInfoOps.dp(host, 4), 0, ApkInfoRootInfoOps.dp(host, 4));
                            rootInfoContent.addView(empty);
                        });
                        return;
                    }
                    final String resolvedPkg = pkgNameStr;
                    String uid = PrivilegeManager.Root.getAppUid(host.context, resolvedPkg);
                    List<String> apkPaths = PrivilegeManager.Root.getAppApkPaths(host.context, resolvedPkg);
                    List<String> dataDirs = PrivilegeManager.Root.getAppDataDirs(host.context, resolvedPkg);
                    // pm path lists base APK first, then splits — show only
                    // the base path to avoid duplicate-looking rows.
                    final String baseApkPath = (apkPaths != null && !apkPaths.isEmpty())
                            ? apkPaths.get(0) : null;
                    AppExecutors.runOnUiIfAlive(host.context, () -> {
                        rootInfoContent.removeAllViews();
                        if (!TextUtils.isEmpty(uid)) ApkInfoRootInfoOps.addRootInfoRow(host, rootInfoContent, "UID", uid, null, ad);
                        if (!TextUtils.isEmpty(baseApkPath)) ApkInfoRootInfoOps.addRootInfoRow(host, rootInfoContent, "APK Path", baseApkPath, baseApkPath, ad);
                        for (String dir : dataDirs) {
                            String label = dir.contains("/data/data/")
                                    || dir.contains("/data/user")
                                    || dir.contains("/data/user_de/") ? "Data Dir" : "External Data Dir";
                            ApkInfoRootInfoOps.addRootInfoRow(host, rootInfoContent, label, dir, dir, ad);
                        }
                        if (rootInfoContent.getChildCount() == 0) {
                            TextView empty = new TextView(host.context);
                            empty.setText(R.string.no_root_info_available);
                            empty.setTextSize(12);
                            empty.setPadding(0, ApkInfoRootInfoOps.dp(host, 4), 0, ApkInfoRootInfoOps.dp(host, 4));
                            rootInfoContent.addView(empty);
                        }
                    });
                });
            });
        }

        ad.show();
        if (isApksSplit) {
            installBtn.setEnabled(false);
            installBtn.setAlpha(0.4f);
            moreBtn.setEnabled(false);
            moreBtn.setAlpha(0.4f);
        }

        // Basic rows are published first; heavier extractors publish independently.
        // Identity changes (APK replaced while the dialog is open) cancel stale writes.
        final String[] appMeta = new String[]{"", ""}; // [0]: label, [1]: version+code
        final boolean[] sigClickable = {false};
        final ApkInfoLoader loader = new ApkInfoLoader(host.context, file, new ApkInfoLoader.Listener() {
            @Override
            public void onBasic(ApkInfoLoader.Basic basic) {
                final io.github.abdu.domain.apk.tools.ApkInfoQuery infoQuery =
                        UiPortsApkTools.apkToolsInfoQuery();
                long candVerCode = basic.versionCode;
                // Installed-package state is live and must be read on every open.
                PackageInfo installed = null;
                try {
                    installed = host.context.getPackageManager().getPackageInfo(basic.packageName, 0);
                } catch (Exception ignored) { }
                final SpannableStringBuilder comparison = new SpannableStringBuilder();
                if (installed == null) {
                    comparison.append(host.context.getString(R.string.not_installed));
                } else {
                    String instVerName = installed.versionName == null ? "" : installed.versionName;
                    long instVerCode = ApkInfoUtil.getVersionCode(installed);
                    comparison.append(instVerName).append(" (").append(String.valueOf(instVerCode)).append(")");
                    if (instVerCode > candVerCode) {
                        int start = comparison.length();
                        comparison.append(" (").append(host.context.getString(R.string.downgrade)).append(")");
                        comparison.setSpan(new ForegroundColorSpan(0xFFFF4444), start,
                                comparison.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else if (candVerCode > instVerCode) {
                        int start = comparison.length();
                        comparison.append(" (").append(host.context.getString(R.string.upgrade)).append(")");
                        comparison.setSpan(new ForegroundColorSpan(0xFF4CAF50), start,
                                comparison.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
                final String finalVerName = (TextUtils.isEmpty(basic.versionName)
                        ? host.context.getString(R.string.version_name_unset) : basic.versionName)
                        + (basic.versionCode > 0 ? " (" + basic.versionCode + ")" : "");
                final CharSequence finalComparison = comparison;
                appMeta[0] = basic.label;
                appMeta[1] = finalVerName;
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    if (!ad.isShowing()) return;
                    if (basic.icon != null) apkIcon.setImageDrawable(basic.icon);
                    apkTitle.setText(basic.label);
                    apkVersionName.setText(finalVerName);
                    verCode.setText(basic.versionCode > 0 ? String.valueOf(basic.versionCode) : "—");
                    pkgName.setText(basic.packageName);
                    // Entry count arrives separately; show only the size until
                    // onEntries supplies the real count (avoid a misleading 0).
                    fileSize.setText(Formatter.formatFileSize(host.context, file.length()));
                    int target = basic.targetSdk;
                    apkTargetSdk.setText(target <= 0 ? host.context.getString(R.string.unknown_sdk)
                            : infoQuery.androidVersionName(target));
                    int min = basic.minSdk;
                    apkMinSdk.setText(min < 0 ? host.context.getString(R.string.unknown_sdk)
                            : infoQuery.androidVersionName(min));
                    apkInstalled.setText(finalComparison);
                });
            }

            @Override
            public void onEntries(int entryCount) {
                final String sizeText = host.context.getString(R.string.fs_entries,
                        Formatter.formatFileSize(host.context, file.length()), entryCount);
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    if (!ad.isShowing()) return;
                    fileSize.setText(sizeText);
                });
            }

            @Override
            public void onSignature(String label, boolean analyzed, String certSha256, boolean clickable) {
                sigClickable[0] = analyzed && clickable;
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    if (!ad.isShowing()) return;
                    signaturesInApk.setText(analyzed ? label : host.context.rss.getString(android.R.string.unknownName));
                });
            }

            @Override
            public void onProtection(boolean protectedApk, String summary) {
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    if (!ad.isShowing()) return;
                    protectedDisplay.setText(protectedApk ? "⚠️ " + summary
                            : host.context.getString(R.string.protection_not_found));
                    protectedDisplay.setTextColor(protectedApk ? 0xFFFF9800
                            : MaterialColors.getColor(protectedDisplay, android.R.attr.textColorPrimary));
                });
            }

            @Override
            public void onNative(boolean il2cpp, boolean nativeLibs, boolean flutter) {
                // Loader publishes from a pool thread; mirror the other rows and
                // touch dialog/scan state on the main thread only.
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    if (!ad.isShowing()) return;
                    ApkInfoNativeScanOps.setNativeScan(host, file, new boolean[]{il2cpp, nativeLibs, flutter});
                });
            }

            @Override
            public void onInvalid() {
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    if (!ad.isShowing()) return;
                    ad.dismiss();
                    try {
                        Uri uri = FileProvider.getUriForFile(host.context, "io.github.abdurazaaqmohammed.MPManager.provider", file);
                        host.context.startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW)
                                .setDataAndType(uri, host.context.getContentResolver().getType(uri))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Open " + fileName));
                    } catch (Exception e) {
                        new ErrorUtil(host.context).showError(e);
                    }
                });
            }
        });
        ad.setOnDismissListener(d -> loader.cancel());

        signaturesInApk.setOnClickListener(v -> {
            if (sigClickable[0]) {
                ad.dismiss();
                host.dialogs.showSignatureInfo(host.context, file);
            }
        });
        View.OnLongClickListener lcl = v -> {
            if (v instanceof TextView tv) CopyUtil.copyToClipboard(ad, tv.getText());
            return true;
        };
        apkIcon.setOnLongClickListener(v -> {
            ApkInfoIconZipOps.exportApkIconZip(host, file, appMeta[0], appMeta[1]);
            return true;
        });
        signaturesInApk.setOnLongClickListener(lcl);
        protectedDisplay.setOnLongClickListener(lcl);
        pkgName.setOnLongClickListener(lcl);
        apkTitle.setOnLongClickListener(lcl);
        apkVersionName.setOnLongClickListener(lcl);
        verCode.setOnLongClickListener(lcl);
        fileSize.setOnLongClickListener(lcl);
        apkTargetSdk.setOnLongClickListener(lcl);
        apkMinSdk.setOnLongClickListener(lcl);
        apkInstalled.setOnLongClickListener(lcl);
        loader.start();
    }

    public static void openZipFile(ApkInfoDialogs host, File file) {
        host.context.loadZipFolderInPane(file, "", host.pane1, true);
    }
}
