package io.github.abdurazaaqmohammed.feature.apk;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Process;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.apk.ApkDeepOptimizer;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.UIHelper;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Unified Optimize APK dialog shared by single-APK actions and multi-APK batch selection.
 */
public final class ApkOptimizeDialog {

    private static final int MAX_PASSES_LIMIT = 5;

    private ApkOptimizeDialog() {
    }

    public static void show(MainActivity context, DialogUtil dialogUtil, UIHelper uiHelper, List<File> apks) {
        if (context == null || dialogUtil == null || apks == null || apks.isEmpty()) return;
        final List<File> targets = new ArrayList<>(apks);

        View ll = LayoutInflater.from(context).inflate(R.layout.dialog_opt, null);
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        final boolean[] sign = {settings.getBoolean("autosign", true)};
        final boolean[] delFiles = {settings.getBoolean("delFiles", true)};
        final boolean[] deepOpt = {settings.getBoolean("deep_optimize", false)};

        CheckBox autosign = ll.findViewById(R.id.autosign);
        autosign.setChecked(sign[0]);
        autosign.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        ll.findViewById(R.id.sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());

        CheckBox deleteFiles = ll.findViewById(R.id.files_to_delete);
        MaterialButton chooseFilesBtn = ll.findViewById(R.id.choose_files_delete);
        deleteFiles.setChecked(delFiles[0]);
        chooseFilesBtn.setEnabled(delFiles[0]);
        deleteFiles.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.edit().putBoolean("delFiles", delFiles[0] = isChecked).apply();
            chooseFilesBtn.setEnabled(isChecked);
        });
        chooseFilesBtn.setOnClickListener(v -> showFilesToDeleteDialog(context, dialogUtil, settings));

        CheckBox deepOptimize = ll.findViewById(R.id.deep_optimize);
        View deepContainer = ll.findViewById(R.id.deep_optimize_options_container);
        deepOptimize.setChecked(deepOpt[0]);
        deepContainer.setVisibility(deepOpt[0] ? View.VISIBLE : View.GONE);
        deepOptimize.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.edit().putBoolean("deep_optimize", deepOpt[0] = isChecked).apply();
            deepContainer.setVisibility(isChecked ? View.VISIBLE : View.GONE);
        });

        MaterialCheckBox removeResources = ll.findViewById(R.id.deep_optimize_remove_resources);
        MaterialCheckBox safeMode = ll.findViewById(R.id.deep_optimize_safe_mode);
        boolean rmResInit = settings.getBoolean("deep_opt_remove_resources", false);
        removeResources.setChecked(rmResInit);
        safeMode.setEnabled(rmResInit);
        removeResources.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.edit().putBoolean("deep_opt_remove_resources", isChecked).apply();
            safeMode.setEnabled(isChecked);
        });
        safeMode.setChecked(settings.getBoolean("deep_opt_safe_mode", true));
        safeMode.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.edit().putBoolean("deep_opt_safe_mode", isChecked).apply());

        MaterialCheckBox preserveDebug = ll.findViewById(R.id.deep_optimize_preserve_debug);
        preserveDebug.setChecked(settings.getBoolean("deep_opt_preserve_debug", true));
        preserveDebug.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.edit().putBoolean("deep_opt_preserve_debug", isChecked).apply());

        MaterialCheckBox removeClasses = ll.findViewById(R.id.deep_optimize_remove_classes);
        removeClasses.setChecked(settings.getBoolean("deep_opt_remove_classes", true));
        removeClasses.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.edit().putBoolean("deep_opt_remove_classes", isChecked).apply());

        MaterialCheckBox removeMethods = ll.findViewById(R.id.deep_optimize_remove_methods);
        TextInputEditText passesInput = ll.findViewById(R.id.deep_optimize_passes);
        boolean rmMethodsInit = settings.getBoolean("deep_opt_remove_methods", true);
        removeMethods.setChecked(rmMethodsInit);
        passesInput.setEnabled(rmMethodsInit);
        removeMethods.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.edit().putBoolean("deep_opt_remove_methods", isChecked).apply();
            passesInput.setEnabled(isChecked);
        });

        MaterialCheckBox removeFields = ll.findViewById(R.id.deep_optimize_remove_fields);
        removeFields.setChecked(settings.getBoolean("deep_opt_remove_fields", true));
        removeFields.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.edit().putBoolean("deep_opt_remove_fields", isChecked).apply());

        int initPasses = Math.max(0, Math.min(MAX_PASSES_LIMIT, settings.getInt("deep_opt_max_passes", 0)));
        passesInput.setText(String.valueOf(initPasses));
        final boolean[] updatingPasses = new boolean[1];
        passesInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }

            @Override
            public void afterTextChanged(Editable s) {
                if (updatingPasses[0]) return;
                String raw = s == null ? "" : s.toString().trim();
                if (raw.isEmpty()) {
                    settings.edit().putInt("deep_opt_max_passes", 0).apply();
                    return;
                }
                try {
                    int value = Integer.parseInt(raw);
                    int clamped = Math.max(0, Math.min(MAX_PASSES_LIMIT, value));
                    if (clamped != value) {
                        updatingPasses[0] = true;
                        s.replace(0, s.length(), String.valueOf(clamped));
                        updatingPasses[0] = false;
                    }
                    settings.edit().putInt("deep_opt_max_passes", clamped).apply();
                } catch (NumberFormatException ignored) {
                }
            }
        });

        dialogUtil.getDialogBuilder()
                .setTitle(R.string.opt)
                .setView(ll)
                .setNegativeButton(context.rss.getString(android.R.string.cancel), null)
                .setPositiveButton(context.rss.getString(R.string.opt), (dialog, which) -> {
                    SignWrapper[] wrapper = new SignWrapper[1];
                    Runnable doOpt = () -> runOptimize(context, targets, deepOpt[0], delFiles[0],
                            sign[0], wrapper[0], settings);
                    Runnable startOpt = () -> {
                        if (sign[0]) {
                            SignWrapper.requireAuth(context, sw -> {
                                wrapper[0] = sw;
                                doOpt.run();
                            });
                        } else {
                            doOpt.run();
                        }
                    };
                    if (deepOpt[0]) {
                        new MaterialAlertDialogBuilder(context)
                                .setTitle(context.rss.getString(R.string.deep_optimize))
                                .setMessage(context.rss.getString(R.string.deep_optimize_warning))
                                .setPositiveButton(context.rss.getString(R.string.opt), (d2, w2) -> startOpt.run())
                                .setNegativeButton(context.rss.getString(android.R.string.cancel), null)
                                .show();
                    } else {
                        startOpt.run();
                    }
                })
                .show();
    }

    private static void showFilesToDeleteDialog(MainActivity context, DialogUtil dialogUtil,
                                                SharedPreferences settings) {
        List<String> filesFiDel = new ArrayList<>(ApkOptimizer.resolveFilesToDelete(settings));
        Collections.sort(filesFiDel);
        ListView listView = new ListView(context);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, R.layout.item_bottom_bar_config, filesFiDel) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                if (convertView == null) {
                    convertView = LayoutInflater.from(context).inflate(R.layout.item_bottom_bar_config, parent, false);
                }
                TextView textLabel = convertView.findViewById(R.id.text_label);
                ImageButton btnEdit = convertView.findViewById(R.id.btn_edit);
                ImageButton btnDelete = convertView.findViewById(R.id.btn_delete);
                textLabel.setText(filesFiDel.get(position));
                btnEdit.setVisibility(View.GONE);
                btnDelete.setOnClickListener(v -> {
                    filesFiDel.remove(position);
                    notifyDataSetChanged();
                });
                return convertView;
            }
        };
        listView.setAdapter(adapter);

        int pad = Math.round(12 * context.getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);

        MaterialButton resetBtn = new MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        resetBtn.setText(context.rss.getString(R.string.reset));
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        resetLp.setMargins(pad, pad, pad, 0);
        resetBtn.setLayoutParams(resetLp);
        resetBtn.setOnClickListener(v -> new MaterialAlertDialogBuilder(context)
                .setMessage(context.rss.getString(R.string.files_to_delete_reset_confirm))
                .setNegativeButton(context.rss.getString(android.R.string.cancel), null)
                .setPositiveButton(context.rss.getString(R.string.reset), (d, w) -> {
                    filesFiDel.clear();
                    filesFiDel.addAll(Arrays.asList(ApkOptimizer.DEFAULT_FILES_TO_DELETE));
                    Collections.sort(filesFiDel);
                    adapter.notifyDataSetChanged();
                })
                .show());
        container.addView(resetBtn);

        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        listView.setLayoutParams(listLp);
        container.addView(listView);

        AlertDialog listDialog = dialogUtil.getDialogBuilder()
                .setTitle(context.rss.getString(R.string.files_to_delete))
                .setNegativeButton(context.rss.getString(android.R.string.cancel), null)
                .setNeutralButton(context.rss.getString(R.string.add), null)
                .setPositiveButton(context.rss.getString(R.string.save), (dialog, which) ->
                        settings.edit().putStringSet("filesToDelete", new HashSet<>(filesFiDel)).apply())
                .setView(container)
                .create();
        listDialog.setOnShowListener(d ->
                listDialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(vAdd -> {
                    EditText et = new EditText(context);
                    dialogUtil.getDialogBuilder()
                            .setTitle(context.rss.getString(R.string.add))
                            .setView(UiFields.wrap(context, et, null, 16))
                            .setNegativeButton(context.rss.getString(android.R.string.cancel), null)
                            .setPositiveButton(context.rss.getString(android.R.string.ok), (d2, w2) -> {
                                String entry = et.getText() == null ? "" : et.getText().toString().trim();
                                if (!entry.isEmpty() && !filesFiDel.contains(entry)) {
                                    filesFiDel.add(entry);
                                    Collections.sort(filesFiDel);
                                    adapter.notifyDataSetChanged();
                                }
                            }).show();
                }));
        listDialog.show();
    }

    private static void runOptimize(MainActivity context, List<File> targets,
                                    boolean deepOpt, boolean delFiles, boolean sign,
                                    SignWrapper wrapper, SharedPreferences settings) {
        ProgressManager pm = new ProgressManager(context, targets.size() <= 1)
                .setOperation(R.string.opt)
                .setFile(targets.get(0))
                .setControllable(true)
                .keepAliveInBackground()
                .show();
        APKLogger logger = pm.getLogger();
        TransferControl control = pm.control();
        Set<String> filesToDelete = delFiles ? ApkOptimizer.resolveFilesToDelete(settings) : null;
        Thread worker = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            int failed = 0;
            int fellBack = 0;
            boolean cancelled = false;
            Throwable lastError = null;
            StringBuilder failures = new StringBuilder();
            try {
                for (int i = 0; i < targets.size(); i++) {
                    control.checkpoint();
                    File apk = targets.get(i);
                    pm.setFile(apk);
                    if (targets.size() > 1) {
                        pm.setProgress(i, targets.size());
                        String msg = context.rss.getString(R.string.optimizing, apk.getName())
                                + " (" + (i + 1) + '/' + targets.size() + ')';
                        pm.setText(msg);
                        logger.logMessage(msg);
                    }
                    try {
                        File opt;
                        if (deepOpt) {
                            logger.logMessage(context.rss.getString(R.string.deep_optimize_running));
                            ApkDeepOptimizer.Result res = ApkDeepOptimizer.optimizeWithReport(
                                    context, apk, filesToDelete, settings, logger, control);
                            opt = res.file;
                            if (res.report.fellBackToRepack) fellBack++;
                        } else {
                            opt = ApkOptimizer.optimize(context, apk, delFiles, settings, logger);
                        }
                        if (sign && wrapper != null) {
                            control.checkpoint();
                            wrapper.signApk(opt);
                        }
                    } catch (TransferCancelledException cancelledEx) {
                        cancelled = true;
                        break;
                    } catch (Throwable t) {
                        failed++;
                        lastError = t;
                        failures.append(apk.getName()).append(": ").append(t.getMessage()).append('\n');
                        logger.logMessage("FAILED: " + apk.getName() + " - " + t);
                        if (t instanceof OutOfMemoryError) {
                            System.gc();
                            break;
                        }
                    }
                }
            } catch (TransferCancelledException cancelledEx) {
                cancelled = true;
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            int finalFailed = failed;
            int finalFellBack = fellBack;
            boolean finalCancelled = cancelled;
            Throwable finalLastError = lastError;
            StringBuilder finalFailures = failures;
            Activity liveHost = pm.getHostActivity();
            final Activity host = (liveHost == null || liveHost.isFinishing() || liveHost.isDestroyed())
                    ? context : liveHost;
            final MainActivity uiContext = host instanceof MainActivity ? (MainActivity) host : context;
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (finalCancelled) {
                    if (host instanceof MainActivity main) main.refreshAllPanes();
                    return;
                }
                if (finalFailed == 1 && targets.size() == 1 && finalLastError != null) {
                    new ErrorUtil(host).showError(finalLastError);
                } else if (finalFailed > 0) {
                    Extensions.showMessage(host, uiContext.rss.getString(R.string.opt_done)
                            + " (" + finalFailed + " failed)");
                    logger.logMessage("Failures:\n" + finalFailures);
                } else if (finalFellBack > 0) {
                    Extensions.showMessage(host, uiContext.rss.getString(R.string.deep_optimize_fallback_notice));
                } else if (targets.size() > 1 || deepOpt) {
                    Extensions.showMessage(host, uiContext.rss.getString(R.string.opt_done));
                }
                if (host instanceof MainActivity main) main.refreshAllPanes();
            });
        }, "apk-optimize");
        worker.setDaemon(true);
        worker.start();
    }
}
