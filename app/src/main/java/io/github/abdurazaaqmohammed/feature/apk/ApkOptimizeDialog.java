package io.github.abdurazaaqmohammed.feature.apk;

import android.app.Activity;
import android.content.Context;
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

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Future;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBatchCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBatchResult;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDeepOptimizePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptOptimizePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSettings;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSigner;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

/**
 * Unified Optimize APK dialog shared by single-APK actions and multi-APK batch selection.
 */
public final class ApkOptimizeDialog {

    private ApkOptimizeDialog() {
    }

    private static void feedback(android.app.Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(android.app.Activity activity,
                                 @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    public static void show(MainActivity context, DialogUtil dialogUtil, UIHelper uiHelper, List<File> apks) {
        if (context == null || dialogUtil == null || apks == null || apks.isEmpty()) return;
        final List<File> targets = new ArrayList<>(apks);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        View ll = BaseDialog.inflate(dialogContext, R.layout.dialog_opt);
        // Inflated through the dialog context, the layout bypasses the
        // activity inflater's app-font factory, and its compact rows need
        // explicit 48dp targets.
        applyBodyChrome(ll, dialogContext);
        ApkOptSettings settings = ServiceLocator.get().apkOptSettings();
        final boolean[] sign = {settings.isAutosign()};
        final boolean[] delFiles = {settings.isDeleteFilesEnabled()};
        final boolean[] deepOpt = {settings.isDeepOptimizeEnabled()};

        CheckBox autosign = ll.findViewById(R.id.autosign);
        autosign.setChecked(sign[0]);
        autosign.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.setAutosign(sign[0] = isChecked));
        ll.findViewById(R.id.sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());

        CheckBox deleteFiles = ll.findViewById(R.id.files_to_delete);
        MaterialButton chooseFilesBtn = ll.findViewById(R.id.choose_files_delete);
        deleteFiles.setChecked(delFiles[0]);
        chooseFilesBtn.setEnabled(delFiles[0]);
        deleteFiles.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.setDeleteFilesEnabled(delFiles[0] = isChecked);
            chooseFilesBtn.setEnabled(isChecked);
        });
        chooseFilesBtn.setOnClickListener(v -> showFilesToDeleteDialog(context, dialogUtil, settings));

        CheckBox deepOptimize = ll.findViewById(R.id.deep_optimize);
        View deepContainer = ll.findViewById(R.id.deep_optimize_options_container);
        deepOptimize.setChecked(deepOpt[0]);
        deepContainer.setVisibility(deepOpt[0] ? View.VISIBLE : View.GONE);
        deepOptimize.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.setDeepOptimizeEnabled(deepOpt[0] = isChecked);
            deepContainer.setVisibility(isChecked ? View.VISIBLE : View.GONE);
        });

        MaterialCheckBox removeResources = ll.findViewById(R.id.deep_optimize_remove_resources);
        MaterialCheckBox safeMode = ll.findViewById(R.id.deep_optimize_safe_mode);
        boolean rmResInit = settings.isDeepOptRemoveResources();
        removeResources.setChecked(rmResInit);
        safeMode.setEnabled(rmResInit);
        removeResources.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.setDeepOptRemoveResources(isChecked);
            safeMode.setEnabled(isChecked);
        });
        safeMode.setChecked(settings.isDeepOptSafeMode());
        safeMode.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.setDeepOptSafeMode(isChecked));

        MaterialCheckBox preserveDebug = ll.findViewById(R.id.deep_optimize_preserve_debug);
        preserveDebug.setChecked(settings.isDeepOptPreserveDebug());
        preserveDebug.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.setDeepOptPreserveDebug(isChecked));

        MaterialCheckBox removeClasses = ll.findViewById(R.id.deep_optimize_remove_classes);
        removeClasses.setChecked(settings.isDeepOptRemoveClasses());
        removeClasses.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.setDeepOptRemoveClasses(isChecked));

        MaterialCheckBox removeMethods = ll.findViewById(R.id.deep_optimize_remove_methods);
        TextInputEditText passesInput = ll.findViewById(R.id.deep_optimize_passes);
        boolean rmMethodsInit = settings.isDeepOptRemoveMethods();
        removeMethods.setChecked(rmMethodsInit);
        passesInput.setEnabled(rmMethodsInit);
        removeMethods.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.setDeepOptRemoveMethods(isChecked);
            passesInput.setEnabled(isChecked);
        });

        MaterialCheckBox removeFields = ll.findViewById(R.id.deep_optimize_remove_fields);
        removeFields.setChecked(settings.isDeepOptRemoveFields());
        removeFields.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.setDeepOptRemoveFields(isChecked));

        int initPasses = settings.getDeepOptMaxPasses();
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
                    settings.setDeepOptMaxPasses(0);
                    return;
                }
                try {
                    int value = Integer.parseInt(raw);
                    int clamped = settings.clampDeepOptMaxPasses(value);
                    if (clamped != value) {
                        updatingPasses[0] = true;
                        s.replace(0, s.length(), String.valueOf(clamped));
                        updatingPasses[0] = false;
                    }
                    settings.setDeepOptMaxPasses(clamped);
                } catch (NumberFormatException ignored) {
                }
            }
        });

        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        builder.setTitle(R.string.opt)
                .setView(KeyboardUtil.boundedScroll(dialogContext, ll))
                .setNegativeButton(context.rss.getString(android.R.string.cancel), null)
                .setPositiveButton(context.rss.getString(R.string.opt), (dialog, which) -> {
                    ReGateway.SigningSession[] session = new ReGateway.SigningSession[1];
                    Runnable doOpt = () -> runOptimize(context, targets, deepOpt[0], delFiles[0],
                            sign[0], session[0]);
                    Runnable startOpt = () -> {
                        if (sign[0]) {
                            ReGatewayHolder.gateway().requireSigningAuth(context, s -> {
                                session[0] = s;
                                doOpt.run();
                            });
                        } else {
                            doOpt.run();
                        }
                    };
                    if (deepOpt[0]) {
                        MaterialAlertDialogBuilder confirmBuilder = BaseDialog.builder(context)
                                .setTitle(R.string.deep_optimize)
                                .setMessage(R.string.deep_optimize_warning)
                                .setPositiveButton(R.string.opt, (d2, w2) -> startOpt.run())
                                .setNegativeButton(android.R.string.cancel, null);
                        AlertDialog confirm = DialogUtil.showHorizontal(confirmBuilder);
                        applyDialogChrome(confirm);
                    } else {
                        startOpt.run();
                    }
                });
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        KeyboardUtil.resizeForIme(dialog);
        applyDialogChrome(dialog);
    }

    private static void showFilesToDeleteDialog(MainActivity context, DialogUtil dialogUtil,
                                                ApkOptSettings settings) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        List<String> filesFiDel = new ArrayList<>(settings.getFilesToDelete());
        Collections.sort(filesFiDel);
        ListView listView = new ListView(dialogContext);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(dialogContext, R.layout.item_bottom_bar_config, filesFiDel) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                if (convertView == null) {
                    convertView = LayoutInflater.from(dialogContext).inflate(R.layout.item_bottom_bar_config, parent, false);
                }
                TextView textLabel = convertView.findViewById(R.id.text_label);
                ImageButton btnEdit = convertView.findViewById(R.id.btn_edit);
                ImageButton btnDelete = convertView.findViewById(R.id.btn_delete);
                textLabel.setText(filesFiDel.get(position));
                AppFont.applyTo(textLabel);
                btnEdit.setVisibility(View.GONE);
                btnDelete.setOnClickListener(v -> {
                    filesFiDel.remove(position);
                    notifyDataSetChanged();
                    updateListHeight(listView, filesFiDel.size(), dialogContext);
                });
                return convertView;
            }
        };
        listView.setAdapter(adapter);

        int pad = dp(dialogContext, 12);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);

        MaterialButton resetBtn = new MaterialButton(dialogContext, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        resetBtn.setText(R.string.reset);
        resetBtn.setMinimumHeight(dp(dialogContext, 48));
        AppFont.applyTo(resetBtn);
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        resetLp.setMargins(pad, pad, pad, 0);
        resetBtn.setLayoutParams(resetLp);
        resetBtn.setOnClickListener(v -> {
            MaterialAlertDialogBuilder resetBuilder = BaseDialog.builder(context)
                    .setMessage(R.string.files_to_delete_reset_confirm)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.reset, (d, w) -> {
                        filesFiDel.clear();
                        filesFiDel.addAll(settings.defaultFilesToDelete());
                        Collections.sort(filesFiDel);
                        adapter.notifyDataSetChanged();
                        updateListHeight(listView, filesFiDel.size(), dialogContext);
                    });
            AlertDialog resetDialog = DialogUtil.showHorizontal(resetBuilder);
            applyDialogChrome(resetDialog);
        });
        container.addView(resetBtn);

        // The reset action stays pinned above the list. The list gets an
        // explicit capped height (280dp / 32% of screen precedent from the
        // command-profile manager) and scrolls internally beyond it; a
        // wrap-content ListView inside a ScrollView measures unbounded.
        updateListHeight(listView, filesFiDel.size(), dialogContext);
        container.addView(listView);

        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        builder.setTitle(R.string.files_to_delete)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.add, null)
                .setPositiveButton(R.string.save, (dialog, which) ->
                        settings.setFilesToDelete(filesFiDel))
                .setView(container);
        AlertDialog listDialog = DialogUtil.showHorizontal(builder);
        if (listDialog != null) {
            applyDialogChrome(listDialog);
            // showHorizontal already showed the dialog, so install now; the
            // listener reinstalls on any re-show. This keeps Add open-ended
            // (the neutral button must not dismiss the list dialog).
            Runnable installNeutral = () -> {
                if (listDialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null) {
                    listDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(vAdd ->
                            showAddFileToDeleteDialog(context, filesFiDel, adapter, listView));
                }
            };
            listDialog.setOnShowListener(d -> installNeutral.run());
            installNeutral.run();
        }
    }

    private static void updateListHeight(ListView listView, int rowCount, Context context) {
        int maxListHeight = Math.min(dp(context, 280), Math.round(
                context.getResources().getDisplayMetrics().heightPixels * 0.32f));
        // Row layout is 48dp buttons inside 12dp vertical padding (~72dp).
        int wanted = Math.max(dp(context, 96), rowCount * dp(context, 72));
        int height = Math.min(maxListHeight, wanted);
        listView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height));
    }

    private static void showAddFileToDeleteDialog(MainActivity context, List<String> filesFiDel,
                                                  ArrayAdapter<String> adapter, ListView listView) {
        ApkOptSettings settings = ServiceLocator.get().apkOptSettings();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext, null, null, false);
        MpFields.allowLongText(field);
        EditText et = field.getEditText();
        LinearLayout column = new LinearLayout(dialogContext);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(dialogContext, 16);
        column.setPadding(pad, pad / 2, pad, pad / 2);
        column.addView(field);
        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        builder.setTitle(R.string.add)
                .setView(KeyboardUtil.boundedScroll(dialogContext, column))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null);
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        KeyboardUtil.resizeForIme(dialog);
        applyDialogChrome(dialog);
        if (dialog != null && dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                field.setError(null);
                String entry = et == null || et.getText() == null ? "" : et.getText().toString().trim();
                try {
                    settings.validateFilesToDeleteEntry(entry);
                } catch (PatternSyntaxException e) {
                    String message = e.getIndex() >= 0
                            ? context.getString(R.string.invalid_regex_at_index, e.getIndex())
                            : context.getString(R.string.invalid_regex);
                    field.setError(message);
                    InvalidRegexDialog.show(context, e);
                    return;
                }
                if (!entry.isEmpty() && !filesFiDel.contains(entry)) {
                    filesFiDel.add(entry);
                    Collections.sort(filesFiDel);
                    adapter.notifyDataSetChanged();
                    updateListHeight(listView, filesFiDel.size(), dialogContext);
                }
                dialog.dismiss();
            });
        }
    }

    // Mirror the rule detection in RepackUtil.
    private static String regexRuleBody(String entry) {
        if (entry == null || entry.startsWith("assets/")) return null;
        if (entry.startsWith("re:")) return entry.substring(3);
        if (entry.startsWith("*") && !hasNonStarRegexSyntax(entry)) return null;
        return containsRegexSyntax(entry) ? entry : null;
    }

    private static boolean containsRegexSyntax(String fd) {
        for (int i = 0; i < fd.length(); i++) {
            if ("\\[](){}*+?|^$".indexOf(fd.charAt(i)) >= 0) return true;
        }
        return false;
    }

    private static boolean hasNonStarRegexSyntax(String fd) {
        for (int i = 0; i < fd.length(); i++) {
            if ("\\[](){}+?|^$".indexOf(fd.charAt(i)) >= 0) return true;
        }
        return false;
    }

    /**
     * Inflated dialog bodies bypass the activity inflater's app-font
     * factory and their compact rows need explicit 48dp targets.
     */
    private static void applyBodyChrome(View root, Context context) {
        int min48 = dp(context, 48);
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof CheckBox || root instanceof MaterialButton) {
            root.setMinimumHeight(min48);
        }
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyBodyChrome(group.getChildAt(i), context);
            }
        }
    }

    // The inflated alert title/message/buttons bypass the activity inflater
    // Factory2 (they inflate through the dialog context), so apply the app
    // font explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static void runOptimize(MainActivity context, List<File> targets,
                                    boolean deepOpt, boolean delFiles, boolean sign,
                                    ReGateway.SigningSession session) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.opt)
                .setFile(targets.get(0))
                .setProgress(0, 100)
                .setItems(0, targets.size())
                .setControllable(true)
                .keepAliveInBackground()
                .show();
        APKLogger logger = pm.getLogger();
        ApkOptTaskControl control = () -> pm.isCancelling() || pm.control().isCancelled();
        ApkOptOptimizePort optimizePort = ServiceLocator.get().apkOptOptimize();
        ApkOptDeepOptimizePort deepPort = deepOpt
                ? ServiceLocator.get().apkOptDeepOptimize() : null;

        final int[] signRange = {0, 100};
        ApkOptSigner signer = null;
        if (sign && session != null) {
            signer = new ApkOptSigner() {
                @Override
                public void sign(File input, File output) throws Exception {
                    session.signApkPreAligned(input, output, pm, signRange[0], signRange[1]);
                }
            };
        }
        final ApkOptSigner batchSigner = signer;

        ApkOptBatchCallback callback = new ApkOptBatchCallback() {
            @Override
            public void onProgress(long done, long total) {
                pm.control().checkpoint();
                signRange[0] = Math.max(0, Math.min((int) done, signRange[1]));
                pm.setProgress((int) done, (int) total);
            }

            @Override
            public void onItemStart(int index, int totalItems, String apkName) {
                int items = Math.max(1, totalItems);
                signRange[1] = ((index + 1) * 100) / items;
                signRange[0] = (index * 100) / items;
                pm.setFile(apkName);
                if (totalItems > 1) {
                    String msg = context.rss.getString(R.string.optimizing, apkName)
                            + " (" + (index + 1) + '/' + totalItems + ')';
                    pm.setText(msg);
                    logger.logMessage(msg);
                }
                if (deepOpt) {
                    logger.logMessage(context.rss.getString(R.string.deep_optimize_running));
                }
            }

            @Override
            public void onItemCount(int completedItems, int totalItems) {
                pm.setItems(completedItems, totalItems);
            }

            @Override
            public void onCurrentFile(String name) {
                pm.setFile(name);
            }

            @Override
            public void onLog(String message) {
                if (message != null) logger.logMessage(message);
            }
        };

        Future<?> worker = AppExecutors.io().submit(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            ApkOptBatchResult result;
            try {
                result = optimizePort.optimizeBatch(targets, deepOpt, delFiles, sign,
                        deepPort, batchSigner, callback, control);
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            Activity liveHost = pm.getHostActivity();
            final Activity host = (liveHost == null || liveHost.isFinishing() || liveHost.isDestroyed())
                    ? context : liveHost;
            final MainActivity uiContext = host instanceof MainActivity ? (MainActivity) host : context;
            final int finalFailed = result.getFailedCount();
            Throwable lastError = result.getLastError();
            if (result.isOutOfMemory() && lastError != null && lastError.getCause() != null) {
                lastError = lastError.getCause();
            }
            final Throwable finalLastError = lastError;
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (result.isCancelled()) {
                    if (host instanceof MainActivity main) main.refreshAllPanes();
                    return;
                }
                if (finalFailed == 1 && result.getTotalTargets() == 1 && finalLastError != null) {
                    new ErrorUtil(host).showError(finalLastError);
                } else if (finalFailed > 0) {
                    feedback(host, uiContext.rss.getString(R.string.opt_done)
                            + " (" + finalFailed + " failed)");
                    logger.logMessage("Failures:\n" + result.getFailureSummary());
                } else if (result.getFellBackCount() > 0) {
                    feedback(host, uiContext.rss.getString(R.string.deep_optimize_fallback_notice));
                } else if (targets.size() > 1 || deepOpt) {
                    feedback(host, uiContext.rss.getString(R.string.opt_done));
                }
                if (host instanceof MainActivity main) main.refreshAllPanes();
            });
        });
        pm.bindFuture(worker);
    }
}
