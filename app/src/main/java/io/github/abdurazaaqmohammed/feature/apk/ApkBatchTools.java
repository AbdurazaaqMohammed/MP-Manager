package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.feature.apk.ApkCompareUtil;
import io.github.abdurazaaqmohammed.re.apk.ApkDeepOptimizer;
import io.github.abdurazaaqmohammed.feature.apk.ApkOptimizer;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;

import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import com.reandroid.apk.APKLogger;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.UIHelper;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;
import java.util.List;
import java.util.Set;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * APK compare + batch optimize/sign workflows extracted from ApkToolsHandler.
 */
public class ApkBatchTools {

    private final MainActivity context;
    private final DialogUtil dialogUtil;
    private final UIHelper uiHelper;
    private final boolean pane1;

    public ApkBatchTools(MainActivity context, DialogUtil dialogUtil, UIHelper uiHelper, boolean pane1) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.uiHelper = uiHelper;
        this.pane1 = pane1;
    }

    public void showCompareApksDialog(File f1, File f2) {
        ProgressManager pm = new ProgressManager(context, true).show();
        AppExecutors.io().execute(() -> {
            try {
                String report = ApkCompareUtil.compare(context, f1, f2);
                pm.dismiss();
                AppExecutors.runOnUiIfAlive(context, () -> {
                    TextView tv = new TextView(context);
                    tv.setText(report);
                    tv.setTextIsSelectable(true);
                    tv.setTextSize(13);
                    tv.setTypeface(Typeface.MONOSPACE);
                    int pad = dp(16);
                    tv.setPadding(pad, pad, pad, pad);
                    ScrollView scroll = new ScrollView(context);
                    scroll.addView(tv);
                    dialogUtil.getDialogBuilder()
                            .setTitle(R.string.compare_apks)
                            .setView(scroll)
                            .setPositiveButton(android.R.string.ok, null)
                            .setNeutralButton(android.R.string.copy, (d, w) -> CopyUtil.copyToClipboard(context, report))
                            .show();
                });
            } catch (Exception e) {
                pm.dismiss();
                new ErrorUtil(context).showError(e);
            }
        });
    }

    public void batchOptimizeApks(List<File> apks) {
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        boolean sign = settings.getBoolean("autosign", true);
        boolean delFiles = settings.getBoolean("delFiles", true);
        if (sign) io.github.abdurazaaqmohammed.re.apk.SignWrapper.requireAuth(context, sw -> runBatchOptimize(apks, delFiles, sw, settings));
        else runBatchOptimize(apks, delFiles, null, settings);
    }

    private void runBatchOptimize(List<File> apks, boolean delFiles, io.github.abdurazaaqmohammed.re.apk.SignWrapper wrapper, SharedPreferences settings) {
        ProgressManager pm = new ProgressManager(context, true).show();
        APKLogger logger = pm.getLogger();
        boolean deepOpt = settings.getBoolean("deep_optimize", false);
        Set<String> filesToDelete = delFiles ? ApkOptimizer.resolveFilesToDelete(settings) : null;
        AppExecutors.io().execute(() -> {
            int failed = 0;
            StringBuilder failures = new StringBuilder();
            for (int i = 0; i < apks.size(); i++) {
                File apk = apks.get(i);
                String msg = context.rss.getString(R.string.optimizing, apk.getName())
                        + " (" + (i + 1) + '/' + apks.size() + ')';
                pm.setText(msg);
                logger.logMessage(msg);
                try {
                    File opt;
                    if (deepOpt) {
                        logger.logMessage(context.rss.getString(R.string.deep_optimize_running));
                        opt = io.github.abdurazaaqmohammed.re.apk.ApkDeepOptimizer.optimize(context, apk, filesToDelete, settings, logger);
                    } else {
                        opt = ApkOptimizer.optimize(context, apk, delFiles, settings, logger);
                    }
                    if (wrapper != null) wrapper.signApk(opt);
                } catch (Exception e) {
                    failed++;
                    failures.append(apk.getName()).append(": ").append(e.getMessage()).append('\n');
                    logger.logMessage("FAILED: " + apk.getName() + " - " + e);
                }
            }
            pm.dismiss();
            int finalFailed = failed;
            StringBuilder finalFailures = failures;
            AppExecutors.runOnUiIfAlive(context, () -> {
                if (finalFailed == 0) {
                    Extensions.showMessage(context, context.rss.getString(R.string.opt_done));
                } else {
                    Extensions.showMessage(context, context.rss.getString(R.string.opt_done)
                            + " (" + finalFailed + " failed)");
                    logger.logMessage("Failures:\n" + finalFailures);
                }
                context.refreshAllPanes();
            });
        });
    }

    private int dp(int dp) {
        return (int) (dp * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
