package io.github.abdurazaaqmohammed.feature.apk;

import android.app.Activity;
import android.content.Context;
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
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.apk.ApkDeepOptimizer;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.UIHelper;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

/**
 * Unified Optimize APK dialog shared by single-APK actions and multi-APK batch selection.
 */
public final class ApkOptimizeDialog {

    private static final int MAX_PASSES_LIMIT = 5;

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

        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        builder.setTitle(R.string.opt)
                .setView(boundedScroll(dialogContext, ll))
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
        applyDialogChrome(dialog);
    }

    private static void showFilesToDeleteDialog(MainActivity context, DialogUtil dialogUtil,
                                                SharedPreferences settings) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        List<String> filesFiDel = new ArrayList<>(ApkOptimizer.resolveFilesToDelete(settings));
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
                        filesFiDel.addAll(Arrays.asList(ApkOptimizer.DEFAULT_FILES_TO_DELETE));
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
                        settings.edit().putStringSet("filesToDelete", new HashSet<>(filesFiDel)).apply())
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
                .setView(boundedScroll(dialogContext, column))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null);
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        applyDialogChrome(dialog);
        if (dialog != null && dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                field.setError(null);
                String entry = et == null || et.getText() == null ? "" : et.getText().toString().trim();
                String body = regexRuleBody(entry);
                if (body != null) {
                    try {
                        Pattern.compile(body);
                    } catch (PatternSyntaxException e) {
                        String message = e.getIndex() >= 0
                                ? context.getString(R.string.invalid_regex_at_index, e.getIndex())
                                : context.getString(R.string.invalid_regex);
                        field.setError(message);
                        InvalidRegexDialog.show(context, e);
                        return;
                    }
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

    /**
     * Wraps a dialog body in the bounded-scroll precedent (48dp minimum
     * viewport, 55% cap): AppCompat replaces custom-view LayoutParams
     * during attachment, so measurement is bounded instead, respecting
     * the space left by the title/actions.
     */
    private static NestedScrollView boundedScroll(Context context, View body) {
        NestedScrollView scroll = new NestedScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(dp(getContext(), 48), Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(body, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static void runOptimize(MainActivity context, List<File> targets,
                                    boolean deepOpt, boolean delFiles, boolean sign,
                                    SignWrapper wrapper, SharedPreferences settings) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.opt)
                .setFile(targets.get(0))
                .setProgress(0, 100)
                .setItems(0, targets.size())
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
            int totalTargets = Math.max(1, targets.size());
            try {
                for (int i = 0; i < targets.size(); i++) {
                    control.checkpoint();
                    File apk = targets.get(i);
                    int itemStart = (i * 100) / totalTargets;
                    int itemEnd = ((i + 1) * 100) / totalTargets;
                    boolean willSign = sign && wrapper != null;
                    int splitPct = willSign ? itemStart + ((itemEnd - itemStart) * 80) / 100 : itemEnd;
                    pm.setFile(apk);
                    pm.setProgress(itemStart, 100);
                    pm.setItems(i, totalTargets);
                    if (targets.size() > 1) {
                        String msg = context.rss.getString(R.string.optimizing, apk.getName())
                                + " (" + (i + 1) + '/' + targets.size() + ')';
                        pm.setText(msg);
                        logger.logMessage(msg);
                    }
                    try {
                        File opt;
                        if (deepOpt) {
                            logger.logMessage(context.rss.getString(R.string.deep_optimize_running));
                            pm.setProgress(itemStart + ((splitPct - itemStart) * 20) / 100, 100);
                            ApkDeepOptimizer.Result res = ApkDeepOptimizer.optimizeWithReport(
                                    context, apk, filesToDelete, settings, logger, control);
                            opt = res.file;
                            if (res.report.fellBackToRepack) fellBack++;
                            pm.setProgress(splitPct, 100);
                        } else {
                            opt = ApkOptimizer.optimize(context, apk, delFiles, settings, logger, control,
                                    (done, total, name) -> {
                                        pm.setScaledProgress(done, total, itemStart, splitPct);
                                        pm.setFile(name);
                                    });
                        }
                        if (willSign) {
                            control.checkpoint();
                            wrapper.signApk(opt, pm, splitPct, itemEnd);
                        }
                        pm.setProgress(itemEnd, 100);
                        pm.setItems(i + 1, totalTargets);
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
                    feedback(host, uiContext.rss.getString(R.string.opt_done)
                            + " (" + finalFailed + " failed)");
                    logger.logMessage("Failures:\n" + finalFailures);
                } else if (finalFellBack > 0) {
                    feedback(host, uiContext.rss.getString(R.string.deep_optimize_fallback_notice));
                } else if (targets.size() > 1 || deepOpt) {
                    feedback(host, uiContext.rss.getString(R.string.opt_done));
                }
                if (host instanceof MainActivity main) main.refreshAllPanes();
            });
        }, "apk-optimize");
        worker.setDaemon(true);
        pm.bindThread(worker);
        worker.start();
    }
}
