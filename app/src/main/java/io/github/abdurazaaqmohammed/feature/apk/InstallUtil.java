package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.feature.apk.ApkInstallDialogHelper;


import android.app.Activity;
import android.content.Context;

import java.io.File;
import java.util.List;

public class InstallUtil {
    public static void installApk(Context context, File file) {
        ServiceLocator.get().apkExtractPackageInstallQuery().installViaSystem(file);
    }

    public static void installApkWithDialog(Activity activity, File file) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new ApkInstallDialogHelper(activity).installSingleApk(file);
    }

    public static void installSplitApksWithDialog(Activity activity, List<File> apkFiles, String archiveName) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new ApkInstallDialogHelper(activity).installSplitApks(apkFiles, archiveName);
    }

    public static void installBatchApksWithDialog(Activity activity, List<File> apkFiles) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || apkFiles == null || apkFiles.isEmpty()) {
            return;
        }
        new ApkInstallDialogHelper(activity).installBatchApks(apkFiles);
    }
}
