package io.github.abdurazaaqmohammed.feature.apk.loginjection;

import android.content.Context;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * APK "more" menu entry for log injection: scans the APK, shows what can be
 * instrumented, runs the patch and offers the normal signing flow.
 */
public final class LogInjectionDialog {

    private static final String PREF_CONSTRUCTORS = "log_inject_constructors";
    private static final String PREF_STATIC_INIT = "log_inject_static_init";
    private static final String PREF_SKIP_LIBRARIES = "log_inject_skip_libraries";
    private static final String PREF_SYNTHETIC = "log_inject_synthetic";

    private LogInjectionDialog() {
    }

    public static void show(MainActivity context, File file) {
        ProgressManager scanPm = new ProgressManager(context, true)
                .setText(context.getString(R.string.log_inject_scanning, file.getName()))
                .show();
        AppExecutors.io().execute(() -> {
            LogInjector.Options options = loadOptions(context);
            LogInjector.ScanResult scan;
            try {
                scan = LogInjector.scan(file, options);
            } catch (Exception e) {
                scanPm.dismiss();
                new ErrorUtil(context).showError(e);
                return;
            }
            scanPm.dismiss();
            context.handler.post(() -> showOptions(context, file, scan));
        });
    }

    private static void showOptions(MainActivity context, File file, LogInjector.ScanResult scan) {
        if (scan.isEmpty()) {
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.log_inject_title)
                    .setMessage(R.string.log_inject_nothing)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(context, 20);
        layout.setPadding(pad, Extensions.dp2px(context, 8), pad, 0);

        TextView summary = new TextView(context);
        summary.setText(context.getString(R.string.log_inject_summary,
                scan.classes, scan.methods, scan.dexFiles));
        layout.addView(summary);

        MaterialSwitch constructors = switchFor(context,
                R.string.log_inject_constructors, PREF_CONSTRUCTORS, true);
        MaterialSwitch staticInit = switchFor(context,
                R.string.log_inject_static_init, PREF_STATIC_INIT, false);
        MaterialSwitch skipLibraries = switchFor(context,
                R.string.log_inject_skip_libraries, PREF_SKIP_LIBRARIES, true);
        MaterialSwitch synthetic = switchFor(context,
                R.string.log_inject_synthetic, PREF_SYNTHETIC, false);

        layout.addView(constructors);
        layout.addView(staticInit);
        layout.addView(skipLibraries);
        layout.addView(synthetic);

        // The switch list grows with every option, and on small or narrow
        // screens it used to push the dialog past the window edge so the Run
        // button was never visible. Cap the content height and scroll inside.
        NestedScrollView scroll = new NestedScrollView(context);
        scroll.setFillViewport(false);
        scroll.addView(layout, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        capContentHeight(context, scroll, layout);

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.log_inject_title)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.log_inject_docs, (d, w) ->
                        Extensions.showMessage(context, R.string.log_inject_docs_message))
                .setPositiveButton(R.string.log_inject_run, (d, w) -> {
                    LogInjector.Options options = new LogInjector.Options();
                    options.includeConstructors = constructors.isChecked();
                    options.includeStaticInitializers = staticInit.isChecked();
                    options.skipLibraries = skipLibraries.isChecked();
                    options.includeSynthetic = synthetic.isChecked();
                    saveOptions(context, options);
                    run(context, file, options);
                })
                .show();
    }

    private static void run(MainActivity context, File file, LogInjector.Options options) {
        ProgressManager pm = new ProgressManager(context, true)
                .setText(context.getString(R.string.log_inject_running, file.getName()))
                .show();
        AppExecutors.io().execute(() -> {
            try {
                File workDir = new File(context.getCacheDir(),
                        "log_inject_" + System.currentTimeMillis());
                LogInjector.Result result = LogInjector.inject(file, workDir, options,
                        pm.getLogger());
                pm.dismiss();
                boolean autosign = PreferenceManager.getDefaultSharedPreferences(context)
                        .getBoolean("autosign", true);
                context.handler.post(() -> {
                    String done = context.getString(
                            R.string.log_inject_done, result.apk.getName(),
                            result.methodsPatched, result.classesPatched);
                    if (!autosign) {
                        // rebuildApk copies the original META-INF verbatim, so
                        // without signing the output carries a stale signature.
                        done += " " + context.getString(R.string.log_inject_unsigned);
                    }
                    Extensions.showMessage(context, done);
                    refresh(context);
                    if (autosign) {
                        SignWrapper.requireAuth(context, wrapper -> {
                            ProgressManager signPm = new ProgressManager(context, true)
                                    .setText(context.getString(
                                            R.string.signing, result.apk.getName())).show();
                            AppExecutors.io().execute(() -> {
                                try {
                                    wrapper.signApk(result.apk);
                                    signPm.dismiss();
                                    refresh(context);
                                } catch (Exception e) {
                                    signPm.dismiss();
                                    new ErrorUtil(context).showError(e);
                                }
                            });
                        });
                    }
                });
            } catch (Exception e) {
                pm.dismiss();
                new ErrorUtil(context).showError(e);
            }
        });
    }

    /**
     * Reserves at most a bit over half the screen for the option list, so the
     * dialog button bar always stays inside the window and the switches scroll
     * when they do not fit.
     */
    private static void capContentHeight(Context context, NestedScrollView scroll, View content) {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int maxHeight = Math.round(metrics.heightPixels * 0.55f);
        int width = metrics.widthPixels - Extensions.dp2px(context, 88);
        content.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST));
        scroll.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(content.getMeasuredHeight(), maxHeight)));
    }

    private static MaterialSwitch switchFor(MainActivity context, int label,
                                            String pref, boolean fallback) {        MaterialSwitch view = new MaterialSwitch(context);
        view.setText(label);
        view.setChecked(PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(pref, fallback));
        view.setPadding(0, Extensions.dp2px(context, 4), 0, Extensions.dp2px(context, 4));
        return view;
    }

    private static LogInjector.Options loadOptions(MainActivity context) {
        LogInjector.Options options = new LogInjector.Options();
        options.includeConstructors = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_CONSTRUCTORS, true);
        options.includeStaticInitializers = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_STATIC_INIT, false);
        options.skipLibraries = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_SKIP_LIBRARIES, true);
        options.includeSynthetic = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_SYNTHETIC, false);
        return options;
    }

    private static void saveOptions(MainActivity context, LogInjector.Options options) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(PREF_CONSTRUCTORS, options.includeConstructors)
                .putBoolean(PREF_STATIC_INIT, options.includeStaticInitializers)
                .putBoolean(PREF_SKIP_LIBRARIES, options.skipLibraries)
                .putBoolean(PREF_SYNTHETIC, options.includeSynthetic)
                .apply();
    }

    private static void refresh(MainActivity context) {
        context.handler.post(() -> {
            try {
                context.refreshAllPanes();
            } catch (Exception ignored) {
            }
        });
    }
}
