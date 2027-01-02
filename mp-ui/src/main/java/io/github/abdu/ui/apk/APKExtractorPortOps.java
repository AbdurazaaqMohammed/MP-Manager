// APKExtractorActivity static port forwards for output folder, dates, signatures and directory delete. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;

import io.github.abdu.app.UiPortsApkExtract;
import android.content.Context;
import java.io.File;

public final class APKExtractorPortOps {
    public static File getAppFolder() {
        return UiPortsApkExtract.apkExtractOperations().getOutputFolder();
    }
    public static File getAppFolder(Context context) {
        return UiPortsApkExtract.apkExtractOperations().getOutputFolder();
    }
    public static String formatDate(long millis, String pattern) {
        return UiPortsApkExtract.apkExtractPackageInstallQuery().formatDate(millis, pattern);
    }
    public static String resolveSigType(File apk) {
        return UiPortsApkExtract.apkExtractInstallAnalysis().resolveSignatureLabel(apk);
    }
    public static void deleteDir(File dir) {
        UiPortsApkExtract.apkExtractOperations().deleteDirectory(dir);
    }
}
