package io.github.abdurazaaqmohammed.feature.apk.loginjection;

import android.content.Context;
import android.widget.LinearLayout;

import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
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
    private static final String PREF_EXIT = "log_inject_exit";
    private static final String PREF_FIELD_READS = "log_inject_field_reads";
    private static final String PREF_FIELD_WRITES = "log_inject_field_writes";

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
            DialogUtil.showHorizontal(BaseDialog.builder(context)
                    .setTitle(R.string.log_inject_title)
                    .setMessage(R.string.log_inject_nothing)
                    .setPositiveButton(android.R.string.ok, null));
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();

        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 20);
        layout.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        MaterialSwitch constructors = switchFor(dialogContext,
                R.string.log_inject_constructors, PREF_CONSTRUCTORS, true);
        MaterialSwitch staticInit = switchFor(dialogContext,
                R.string.log_inject_static_init, PREF_STATIC_INIT, false);
        MaterialSwitch skipLibraries = switchFor(dialogContext,
                R.string.log_inject_skip_libraries, PREF_SKIP_LIBRARIES, true);
        MaterialSwitch synthetic = switchFor(dialogContext,
                R.string.log_inject_synthetic, PREF_SYNTHETIC, false);
        MaterialSwitch exit = switchFor(dialogContext,
                R.string.log_inject_exit, PREF_EXIT, true);
        MaterialSwitch fieldReads = switchFor(dialogContext,
                R.string.log_inject_field_reads, PREF_FIELD_READS, false);
        MaterialSwitch fieldWrites = switchFor(dialogContext,
                R.string.log_inject_field_writes, PREF_FIELD_WRITES, false);

        layout.addView(constructors);
        layout.addView(staticInit);
        layout.addView(skipLibraries);
        layout.addView(synthetic);
        layout.addView(exit);
        layout.addView(fieldReads);
        layout.addView(fieldWrites);

        builder.setTitle(R.string.log_inject_title)
                .setMessage(context.getString(R.string.log_inject_summary,
                        scan.classes, scan.methods, scan.dexFiles))
                .setView(layout)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.log_inject_docs, (d, w) ->
                        MpFeedback.show(context,
                                context.getString(R.string.log_inject_docs_message), null))
                .setPositiveButton(R.string.log_inject_run, (d, w) -> {
                    LogInjector.Options options = new LogInjector.Options();
                    options.includeConstructors = constructors.isChecked();
                    options.includeStaticInitializers = staticInit.isChecked();
                    options.skipLibraries = skipLibraries.isChecked();
                    options.includeSynthetic = synthetic.isChecked();
                    options.logExit = exit.isChecked();
                    options.logFieldReads = fieldReads.isChecked();
                    options.logFieldWrites = fieldWrites.isChecked();
                    saveOptions(context, options);
                    run(context, file, options);
                });
        DialogUtil.showHorizontal(builder);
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
                    if (options.logExit && result.returnSites > 0) {
                        done += " " + context.getString(
                                R.string.log_inject_exit_count, result.returnSites);
                    }
                    if (result.fieldSites > 0) {
                        done += " " + context.getString(
                                R.string.log_inject_field_count, result.fieldSites);
                    }
                    if (result.methodsSkipped > 0) {
                        done += " " + context.getString(
                                R.string.log_inject_skipped_count, result.methodsSkipped);
                    }
                    if (!autosign) {
                        // rebuildApk copies the original META-INF verbatim, so
                        // without signing the output carries a stale signature.
                        done += " " + context.getString(R.string.log_inject_unsigned);
                    }
                    MpFeedback.show(context, done, null);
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

    private static MaterialSwitch switchFor(Context context, int label,
                                            String pref, boolean fallback) {
        MaterialSwitch view = MpFields.switchControl(context, context.getString(label),
                PreferenceManager.getDefaultSharedPreferences(context)
                        .getBoolean(pref, fallback), null);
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
        options.logExit = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_EXIT, true);
        options.logFieldReads = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_FIELD_READS, false);
        options.logFieldWrites = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_FIELD_WRITES, false);
        return options;
    }

    private static void saveOptions(MainActivity context, LogInjector.Options options) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(PREF_CONSTRUCTORS, options.includeConstructors)
                .putBoolean(PREF_STATIC_INIT, options.includeStaticInitializers)
                .putBoolean(PREF_SKIP_LIBRARIES, options.skipLibraries)
                .putBoolean(PREF_SYNTHETIC, options.includeSynthetic)
                .putBoolean(PREF_EXIT, options.logExit)
                .putBoolean(PREF_FIELD_READS, options.logFieldReads)
                .putBoolean(PREF_FIELD_WRITES, options.logFieldWrites)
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
