// APKExtractorActivity navigation, package locate and finished dialogs. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.misc.AppExecutors;
import android.app.Activity;
import android.content.Intent;
import java.io.File;

public final class APKExtractorNavOps {
    public static void refreshDateStrings(APKExtractorActivity host) {
        for (int i = 0; i < 2; i++) {
            if (host.appAdapter[i] != null) host.appAdapter[i].notifyDataSetChanged();
        }
    }
    public static void openInFileManager(APKExtractorActivity host, String path) {
        if (path == null || path.isEmpty()) return;
        host.setResult(Activity.RESULT_OK, new Intent().putExtra("dirToLoad", path));
        host.finish();
    }
    /**
     * Opens a new MainActivity on top to locate and highlight the package file.
     * No CLEAR_TOP/SINGLE_TOP flag is used on purpose: this screen stays on the
     * back stack, so pressing Back returns here instead of exiting the app.
     * MainActivity's onResume consumes "locatePath" (parent folder + highlight)
     * and clears it, so revisiting this screen never re-triggers the locate.
     */
    static void locateInstallPackage(APKExtractorActivity host, File file) {
        if (file == null) return;
        Intent open = new Intent(host, MainActivity.class);
        open.putExtra("locatePath", file.getAbsolutePath());
        // Marks this instance as a locate overlay: Back must pop it to reveal
        // App Manager beneath, not run MainActivity's go-up/exit logic.
        open.putExtra("back_pops_to_caller", true);
        host.startActivity(open);
    }
    /** Shared by the toolbar up-arrow and the system back gesture. */
    static void handleBack(APKExtractorActivity host) {
        host.onBackPressed();
    }
    public static Runnable showFinishedDialog(APKExtractorActivity host, String outputPath) {
        return showFinishedDialog(host, outputPath, null);
    }
    public static Runnable showFinishedDialog(APKExtractorActivity host, String outputPath, ProgressManager pm) {
        return () -> {
            if(pm != null) pm.dismiss();
            if (!host.errorOccurred && AppExecutors.isActivityAlive(host))
                APKExtractorChromeOps.styleAlertDialog(host, BaseDialog.builder(host)
                        .setTitle(R.string.info)
                        .setMessage(host.rss.getString(R.string.success_saved, outputPath))
                        .setNegativeButton(R.string.locate, (dialog, which) -> {
                            File file = new File(outputPath);
                            Intent res = new Intent();
                            res.putExtra("dirToLoad", file.isDirectory() ? outputPath : file.getParent());
                            if (!file.isDirectory()) {
                                res.putExtra("highlightName", file.getName());
                            }
                            host.setResult(Activity.RESULT_OK, res);
                            host.finish();
                        })
                        .setPositiveButton(android.R.string.ok, null)
                        .create());
            host.errorOccurred = false;
        };
    }
}
