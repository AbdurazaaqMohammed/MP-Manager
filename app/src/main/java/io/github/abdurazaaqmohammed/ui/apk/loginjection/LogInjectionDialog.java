package io.github.abdurazaaqmohammed.ui.apk.loginjection;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Rect;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.loginjection.LogInjector;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.domain.io.ProgressMath;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;

/** APK "more" menu entry for log injection: scans the APK, shows what can be instrumented, runs the patch and offers the normal signing flow. */
public final class LogInjectionDialog {

    private static final String PREF_CONSTRUCTORS = "log_inject_constructors";
    private static final String PREF_STATIC_INIT = "log_inject_static_init";
    private static final String PREF_SKIP_LIBRARIES = "log_inject_skip_libraries";
    private static final String PREF_SYNTHETIC = "log_inject_synthetic";
    private static final String PREF_EXIT = "log_inject_exit";
    private static final String PREF_FIELD_READS = "log_inject_field_reads";
    private static final String PREF_FIELD_WRITES = "log_inject_field_writes";
    private static final String PREF_ARGUMENTS = "log_inject_arguments";
    private static final String PREF_RETURN_VALUES = "log_inject_return_values";
    private static final String PREF_LEVEL = "log_inject_level";
    private static final String PREF_OUTPUT_MODE = "log_inject_output_mode";
    private static final String PREF_LOG_PATH = "log_inject_log_path";
    private static final String[] LOG_LEVELS = {"v", "d", "i", "w", "e"};
    private static final int[] LOG_LEVEL_LABELS = {
            R.string.log_inject_level_verbose,
            R.string.log_inject_level_debug,
            R.string.log_inject_level_info,
            R.string.log_inject_level_warn,
            R.string.log_inject_level_error
    };
    private static final String[] OUTPUT_MODES = {
            LogInjector.OUTPUT_FILE_AND_LOGCAT,
            LogInjector.OUTPUT_FILE_ONLY,
            LogInjector.OUTPUT_LOGCAT_ONLY
    };
    private static final int[] OUTPUT_MODE_LABELS = {
            R.string.log_inject_output_both,
            R.string.log_inject_output_file,
            R.string.log_inject_output_logcat
    };

    private LogInjectionDialog() {
    }

    public static void show(ReHost context, File file) {
        ProgressManager scanPm = new ProgressManager((android.app.Activity) context.context(), false)
                .setCancellable(true)
                .setProgress(0, 100)
                .setOperation(context.context().getString(R.string.log_inject_title))
                .setFile(file.getName())
                .setText(context.context().getString(R.string.log_inject_scanning, file.getName()))
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            LogInjector.Options options = loadOptions(context);
            LogInjector.ScanResult scan;
            try {
                scan = LogInjector.scan(file, options, (done, total) -> {
                    scanPm.control().checkpoint();
                    scanPm.setProgress(ProgressMath.scaledPercent(done, Math.max(1, total), 0, 100), 100);
                });
                if (scanPm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                context.uiHandler().post(() -> {
                    if (!scanPm.isCancelling()) showOptions(context, file, scan);
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)
                        || scanPm.isCancelling()
                        || Thread.currentThread().isInterrupted()) {
                    return;
                }
                new ErrorUtil((android.app.Activity) context.context()).showError(e);
            } finally {
                scanPm.onFinished();
                scanPm.dismiss();
            }
        });
        scanPm.bindFuture(future);
    }

    private static void showOptions(ReHost context, File file, LogInjector.ScanResult scan) {
        if (scan.isEmpty()) {
            DialogUtil.showStyled(BaseDialog.builder(context.context())
                    .setTitle(R.string.log_inject_title)
                    .setMessage(R.string.log_inject_nothing)
                    .setPositiveButton(android.R.string.ok, null));
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context.context());
        Context dialogContext = builder.getContext();

        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 20);
        layout.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        TextView summary = new TextView(dialogContext);
        summary.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        summary.setTextColor(MaterialColors.getColor(summary,
                com.google.android.material.R.attr.colorOnSurface));
        summary.setText(dialogContext.getString(R.string.log_inject_summary,
                scan.classes, scan.methods, scan.dexFiles));
        AppFont.applyTo(summary);
        layout.addView(summary);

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
        MaterialSwitch arguments = switchFor(dialogContext,
                R.string.log_inject_arguments, PREF_ARGUMENTS, false);
        MaterialSwitch returnValues = switchFor(dialogContext,
                R.string.log_inject_return_values, PREF_RETURN_VALUES, false);
        MaterialSwitch fieldReads = switchFor(dialogContext,
                R.string.log_inject_field_reads, PREF_FIELD_READS, false);
        MaterialSwitch fieldWrites = switchFor(dialogContext,
                R.string.log_inject_field_writes, PREF_FIELD_WRITES, false);

        // Return values only exist when exits are instrumented.
        returnValues.setEnabled(exit.isChecked());
        exit.setOnCheckedChangeListener((button, checked) -> returnValues.setEnabled(checked));

        String[] levelLabels = new String[LOG_LEVEL_LABELS.length];
        for (int i = 0; i < LOG_LEVEL_LABELS.length; i++) {
            levelLabels[i] = dialogContext.getString(LOG_LEVEL_LABELS[i]);
        }
        int[] selectedLevel = {savedLevelIndex(context.context())};
        TextInputLayout levelField = MpFields.exposedSelect(dialogContext,
                dialogContext.getString(R.string.log_inject_level), levelLabels,
                selectedLevel[0], index -> selectedLevel[0] = index);

        String[] outputLabels = new String[OUTPUT_MODE_LABELS.length];
        for (int i = 0; i < OUTPUT_MODE_LABELS.length; i++) {
            outputLabels[i] = dialogContext.getString(OUTPUT_MODE_LABELS[i]);
        }
        int[] selectedOutput = {savedOutputIndex(context.context())};

        String savedPath = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getString(PREF_LOG_PATH, LogInjector.DEFAULT_LOG_PATH);
        TextInputLayout pathField = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.log_inject_file_path),
                LogInjector.DEFAULT_LOG_PATH, false);
        pathField.setHelperText(dialogContext.getString(R.string.log_inject_file_path_helper));
        EditText pathInput = pathField.getEditText();
        if (pathInput != null) {
            pathInput.setText(savedPath);
            pathInput.setSelection(pathInput.length());
        }

        TextView pathPreview = new TextView(dialogContext);
        pathPreview.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        pathPreview.setTextColor(MaterialColors.getColor(pathPreview,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(pathPreview);

        Runnable syncPathVisibilityAndPreview = () -> {
            String mode = OUTPUT_MODES[Math.max(0, Math.min(OUTPUT_MODES.length - 1, selectedOutput[0]))];
            boolean logToFile = !LogInjector.OUTPUT_LOGCAT_ONLY.equals(mode);
            int vis = logToFile ? View.VISIBLE : View.GONE;
            pathField.setVisibility(vis);
            pathPreview.setVisibility(vis);
            if (logToFile) {
                String rawTemplate = pathInput != null && pathInput.getText() != null
                        ? pathInput.getText().toString() : savedPath;
                String preview = LogInjector.previewLogPath(rawTemplate, scan.packageName);
                pathPreview.setText(dialogContext.getString(R.string.log_inject_path_preview, preview));
            }
        };

        TextInputLayout outputField = MpFields.exposedSelect(dialogContext,
                dialogContext.getString(R.string.log_inject_output_mode), outputLabels,
                selectedOutput[0], index -> {
                    selectedOutput[0] = index;
                    syncPathVisibilityAndPreview.run();
                });

        if (pathInput != null) {
            pathInput.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    syncPathVisibilityAndPreview.run();
                }
            });
        }
        syncPathVisibilityAndPreview.run();

        layout.addView(constructors);
        layout.addView(staticInit);
        layout.addView(skipLibraries);
        layout.addView(synthetic);
        layout.addView(exit);
        layout.addView(arguments);
        layout.addView(returnValues);
        layout.addView(fieldReads);
        layout.addView(fieldWrites);
        layout.addView(levelField, topMarginParams(dialogContext, 8));
        layout.addView(outputField, topMarginParams(dialogContext, 8));
        layout.addView(pathField, topMarginParams(dialogContext, 8));
        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        previewLp.topMargin = Extensions.dp2px(dialogContext, 4);
        previewLp.bottomMargin = Extensions.dp2px(dialogContext, 4);
        layout.addView(pathPreview, previewLp);

        OptionsScrollView scroll = new OptionsScrollView(dialogContext,
                ((android.app.Activity) context.context()).getWindow().getDecorView());
        scroll.setFillViewport(false);
        scroll.addView(layout, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Material's default portrait background insets (80dp top/bottom) eat
        // most of a short window before the title/actions get any room. Use
        // the 24dp insets Material itself uses for land/small configurations.
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        builder.setTitle(R.string.log_inject_title)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.log_inject_docs, (d, w) ->
                        MpFeedback.show((android.app.Activity) context.context(),
                                context.context().getString(R.string.log_inject_docs_message), null))
                .setPositiveButton(R.string.log_inject_run, (d, w) -> {
                    LogInjector.Options options = new LogInjector.Options();
                    options.includeConstructors = constructors.isChecked();
                    options.includeStaticInitializers = staticInit.isChecked();
                    options.skipLibraries = skipLibraries.isChecked();
                    options.includeSynthetic = synthetic.isChecked();
                    options.logExit = exit.isChecked();
                    options.logArguments = arguments.isChecked();
                    options.logReturnValues = returnValues.isChecked();
                    options.logFieldReads = fieldReads.isChecked();
                    options.logFieldWrites = fieldWrites.isChecked();
                    options.logLevel = LOG_LEVELS[Math.max(0,
                            Math.min(LOG_LEVELS.length - 1, selectedLevel[0]))];
                    options.outputMode = OUTPUT_MODES[Math.max(0,
                            Math.min(OUTPUT_MODES.length - 1, selectedOutput[0]))];
                    String pathVal = pathInput != null && pathInput.getText() != null
                            ? pathInput.getText().toString() : LogInjector.DEFAULT_LOG_PATH;
                    options.logFilePath = LogInjector.normalizeLogPath(pathVal);
                    options.packageName = scan.packageName != null ? scan.packageName : "";
                    saveOptions(context, options);
                    run(context, file, options, scan);
                });
        AlertDialog dialog = DialogUtil.showStyled(builder);
        KeyboardUtil.resizeForIme(dialog);
        scroll.setDialogWindow(dialog.getWindow());
    }

    private static void run(ReHost context, File file, LogInjector.Options options,
                            LogInjector.ScanResult scan) {
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                .setCancellable(true)
                .setHideable(true)
                .setProgress(0, 100)
                .setOperation(context.context().getString(R.string.log_inject_title))
                .setFile(file.getName())
                .setText(context.context().getString(R.string.log_inject_running, file.getName()))
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            com.reandroid.apk.APKLogger logger = pm.getLogger(15, 90);
            File workDir = new File(context.context().getCacheDir(),
                    "log_inject_" + System.currentTimeMillis());
            LogInjector.Result result = null;
            try {
                pm.control().checkpoint();
                pm.setProgress(15, 100);
                result = LogInjector.inject(file, workDir, options, logger, scan, pm.control(),
                        (completed, total) -> {
                            pm.control().checkpoint();
                            pm.setProgress(ProgressMath.scaledPercent(completed, Math.max(1, total), 15, 90), 100);
                        },
                        (completed, total, name) -> {
                            pm.control().checkpoint();
                            pm.setProgress(ProgressMath.scaledPercent(completed, Math.max(1, total), 90, 98), 100);
                        });
                pm.control().checkpoint();
                pm.setProgress(100, 100);
                try {
                    logger.close();
                } catch (Exception ignored) {
                }
                pm.onFinished();
                pm.dismiss();
                final LogInjector.Result finalResult = result;
                boolean autosign = PreferenceManager.getDefaultSharedPreferences(context.context())
                        .getBoolean("autosign", true);
                context.uiHandler().post(() -> {
                    refresh(context);
                    if (autosign) {
                        ReGatewayHolder.gateway().apkSigningApi().requireSigningKey((androidx.appcompat.app.AppCompatActivity) context.context(), wrapper -> {
                            ProgressManager signPm = new ProgressManager((android.app.Activity) context.context(), false)
                                    .setCancellable(true)
                                    .setProgress(0, 100)
                                    .setOperation(context.context().getString(R.string.signing_card))
                                    .setFile(finalResult.apk.getName())
                                    .setText(context.context().getString(
                                            R.string.signing, finalResult.apk.getName())).show();
                            Future<?> signFuture = AppExecutors.io().submit(() -> {
                                boolean signedOk = false;
                                boolean signCancelled = false;
                                try {
                                    wrapper.setControl(signPm.control());
                                    wrapper.signApk(finalResult.apk, signPm);
                                    refresh(context);
                                    signedOk = true;
                                } catch (Exception e) {
                                    if (TransferCancelledException.isCancellation(e) || signPm.isCancelling()) {
                                        signCancelled = true;
                                    } else {
                                        new ErrorUtil((android.app.Activity) context.context()).showError(e);
                                    }
                                } finally {
                                    signPm.onFinished();
                                    signPm.dismiss();
                                }
                                if (signCancelled) {
                                    AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () ->
                                            MpFeedback.show((android.app.Activity) context.context(), context.context().getString(R.string.cancelled), null));
                                }
                                // The injected APK exists on disk in every outcome.
                                // Always report its path and the log file paths.
                                boolean unsigned = !signedOk;
                                context.uiHandler().post(() -> showCompletionDialog(
                                        context, finalResult, options, unsigned));
                            });
                            signPm.bindFuture(signFuture);
                        }, () -> context.uiHandler().post(() -> showCompletionDialog(
                                context, finalResult, options, true)));
                    } else {
                        showCompletionDialog(context, finalResult, options, true);
                    }
                });
            } catch (OutOfMemoryError oom) {
                com.reandroid.apkeditor.Util.deleteDir(workDir);
                if (result != null && result.apk != null) //noinspection ResultOfMethodCallIgnored
                    result.apk.delete();
                System.gc();
                AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> new ErrorUtil((android.app.Activity) context.context()).showError(
                        new OutOfMemoryError(context.context().getString(R.string.out_of_memory_operation))));
            } catch (Exception e) {
                com.reandroid.apkeditor.Util.deleteDir(workDir);
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    if (result != null && result.apk != null) //noinspection ResultOfMethodCallIgnored
                        result.apk.delete();
                    AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () ->
                            MpFeedback.show((android.app.Activity) context.context(), context.context().getString(R.string.cancelled), null));
                    return;
                }
                new ErrorUtil((android.app.Activity) context.context()).showError(e);
            } finally {
                try {
                    logger.close();
                } catch (Exception ignored) {
                }
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    /**
     * AppCompat replaces the custom root's LayoutParams when attaching it.
     * Enforce the bound on every measure instead, using the current window and
     * reserving the full title/action panels (including stacked shared actions).
     */
    private static final class OptionsScrollView extends NestedScrollView {
        private final View hostDecor;
        private final Rect visibleFrame = new Rect();

        OptionsScrollView(Context context, View hostDecor) {
            super(context);
            this.hostDecor = hostDecor;
        }

        private int lastRelayoutKey = Integer.MIN_VALUE;
        private Window dialogWindow;

        void setDialogWindow(Window window) {
            this.dialogWindow = window;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            hostDecor.getWindowVisibleDisplayFrame(visibleFrame);
            int windowHeight = visibleFrame.height();
            int metricsHeight = getResources().getDisplayMetrics().heightPixels;
            if (windowHeight <= 0) {
                windowHeight = metricsHeight;
            } else {
                // The host decor can extend under the navigation bar while the
                // dialog window is framed inside it. Display metrics exclude
                // the nav inset, so metrics minus the status offset is the
                // dialog's real available height; never plan taller than it.
                int dialogAvailable = metricsHeight - visibleFrame.top;
                if (dialogAvailable > 0) windowHeight = Math.min(windowHeight, dialogAvailable);
            }
            View root = getRootView();
            ViewGroup.LayoutParams windowParams = root.getLayoutParams();
            if (windowParams != null && windowParams.height > 0) {
                windowHeight = Math.min(windowHeight, windowParams.height);
            }

            int topPanelH = panelHeight(root.findViewById(androidx.appcompat.R.id.topPanel),
                    widthMeasureSpec);
            int buttonPanelH = panelHeight(root.findViewById(androidx.appcompat.R.id.buttonPanel),
                    widthMeasureSpec);
            int reserved = topPanelH + buttonPanelH;
            // Include custom-panel, dialog and window background insets. These
            // are outside the scroll viewport and must fit alongside the actions.
            View child = this;
            for (ViewParent parent = getParent(); parent instanceof View; parent = child.getParent()) {
                View ancestor = (View) parent;
                reserved += ancestor.getPaddingTop() + ancestor.getPaddingBottom();
                if (child.getLayoutParams() instanceof ViewGroup.MarginLayoutParams margins) {
                    reserved += margins.topMargin + margins.bottomMargin;
                }
                child = ancestor;
            }
            int cap55 = Math.round(windowHeight * 0.55f);
            int maxHeight = Math.max(0, Math.min(cap55, windowHeight - reserved));
            if (windowHeight > 0) {
                // Never let panel/inset accounting (or AppCompat allocating this
                // viewport 0px during a resize) collapse the options to nothing:
                // keep a sane minimum viewport, still within the 55% cap.
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
            }
            // AppCompat's AlertDialogLayout distributes its height spec between
            // the panels and this viewport. During a display resize that spec
            // can lag the settled window (stale metrics/frame), squeezing the
            // action panel even though the settled window has room. Measure to
            // our own cap regardless of the allocation, and request one fresh
            // pass when the allocation cannot hold viewport + actions; the
            // settled pass then allocates correctly. Guarded per
            // window/metrics/panel state so it cannot loop.
            int specMode = MeasureSpec.getMode(heightMeasureSpec);
            int specSize = MeasureSpec.getSize(heightMeasureSpec);
            if (specMode != MeasureSpec.UNSPECIFIED && specSize != maxHeight
                    && specSize < maxHeight + buttonPanelH) {
                int key = windowHeight;
                key = key * 31 + getResources().getDisplayMetrics().heightPixels;
                key = key * 31 + getResources().getDisplayMetrics().widthPixels;
                key = key * 31 + topPanelH + buttonPanelH;
                if (key != lastRelayoutKey) {
                    lastRelayoutKey = key;
                    post(() -> {
                        // requestLayout alone remeasures within the stale window
                        // frame; re-setting the wrap-content layout forces the
                        // window manager to recompute the frame for the settled
                        // display, after which the panels allocate correctly.
                        if (dialogWindow != null) {
                            dialogWindow.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT);
                        } else {
                            View r = getRootView();
                            if (r != null) r.requestLayout();
                        }
                    });
                }
            }
            super.onMeasure(widthMeasureSpec,
                    MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
        }

        private static int panelHeight(View panel, int widthMeasureSpec) {
            if (panel == null || panel.getVisibility() == View.GONE) return 0;
            panel.measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int height = panel.getMeasuredHeight();
            if (panel.getLayoutParams() instanceof ViewGroup.MarginLayoutParams margins) {
                height += margins.topMargin + margins.bottomMargin;
            }
            return height;
        }
    }

    private static MaterialSwitch switchFor(Context context, int label,
                                            String pref, boolean fallback) {
        MaterialSwitch view = MpFields.switchControl(context, context.getString(label),
                PreferenceManager.getDefaultSharedPreferences(context)
                        .getBoolean(pref, fallback), null);
        view.setPadding(0, Extensions.dp2px(context, 4), 0, Extensions.dp2px(context, 4));
        return view;
    }

    private static LogInjector.Options loadOptions(ReHost context) {
        LogInjector.Options options = new LogInjector.Options();
        options.includeConstructors = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_CONSTRUCTORS, true);
        options.includeStaticInitializers = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_STATIC_INIT, false);
        options.skipLibraries = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_SKIP_LIBRARIES, true);
        options.includeSynthetic = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_SYNTHETIC, false);
        options.logExit = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_EXIT, true);
        options.logArguments = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_ARGUMENTS, false);
        options.logReturnValues = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_RETURN_VALUES, false);
        options.logFieldReads = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_FIELD_READS, false);
        options.logFieldWrites = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getBoolean(PREF_FIELD_WRITES, false);
        options.logLevel = PreferenceManager.getDefaultSharedPreferences(context.context())
                .getString(PREF_LEVEL, "d");
        options.outputMode = LogInjector.normalizeOutputMode(
                PreferenceManager.getDefaultSharedPreferences(context.context())
                        .getString(PREF_OUTPUT_MODE, LogInjector.OUTPUT_FILE_AND_LOGCAT));
        options.logFilePath = LogInjector.normalizeLogPath(
                PreferenceManager.getDefaultSharedPreferences(context.context())
                        .getString(PREF_LOG_PATH, LogInjector.DEFAULT_LOG_PATH));
        return options;
    }

    private static int savedOutputIndex(Context context) {
        String saved = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_OUTPUT_MODE, LogInjector.OUTPUT_FILE_AND_LOGCAT);
        for (int i = 0; i < OUTPUT_MODES.length; i++) {
            if (OUTPUT_MODES[i].equals(saved)) return i;
        }
        return 0;
    }

    private static void showCompletionDialog(ReHost context, LogInjector.Result finalResult,
                                             LogInjector.Options options, boolean unsigned) {
        if (context == null || ((android.app.Activity) context.context()).isFinishing()
                || ((android.app.Activity) context.context()).isDestroyed() || finalResult == null) {
            return;
        }
        StringBuilder message = new StringBuilder();
        message.append(context.context().getString(
                R.string.log_inject_done, finalResult.apk.getName(),
                finalResult.methodsPatched, finalResult.classesPatched));
        if (options.logExit && finalResult.returnSites > 0) {
            message.append('\n').append(context.context().getString(
                    R.string.log_inject_exit_count, finalResult.returnSites));
        }
        if (finalResult.fieldSites > 0) {
            message.append('\n').append(context.context().getString(
                    R.string.log_inject_field_count, finalResult.fieldSites));
        }
        if (finalResult.methodsSkipped > 0) {
            message.append('\n').append(context.context().getString(
                    R.string.log_inject_skipped_count, finalResult.methodsSkipped));
        }
        if (unsigned) {
            message.append('\n').append(context.context().getString(R.string.log_inject_unsigned));
        }
        if (finalResult.resolvedLogPath != null) {
            message.append("\n\n").append(context.context().getString(
                    R.string.log_inject_done_file_paths,
                    finalResult.resolvedLogPath, finalResult.fallbackLogPath));
        } else {
            message.append("\n\n").append(context.context().getString(R.string.log_inject_done_logcat_only));
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context.context())
                .setTitle(R.string.log_inject_title)
                .setMessage(message.toString())
                .setPositiveButton(android.R.string.ok, null);
        if (finalResult.resolvedLogPath != null) {
            String copyTarget = LogInjector.copyableLogPath(finalResult.resolvedLogPath);
            builder.setNeutralButton(R.string.log_inject_copy_path, (d, w) -> {
                ClipboardManager cm = (ClipboardManager) context.context().getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("log_path", copyTarget));
                    MpFeedback.show((android.app.Activity) context.context(), context.context().getString(R.string.copied), null);
                }
            });
        }
        DialogUtil.showStyled(builder);
    }

    private static LinearLayout.LayoutParams topMarginParams(Context context, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Extensions.dp2px(context, topDp);
        return lp;
    }

    private static int savedLevelIndex(Context context) {
        String saved = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_LEVEL, "d");
        for (int i = 0; i < LOG_LEVELS.length; i++) {
            if (LOG_LEVELS[i].equals(saved)) return i;
        }
        return 1;
    }

    private static void saveOptions(ReHost context, LogInjector.Options options) {
        PreferenceManager.getDefaultSharedPreferences(context.context()).edit()
                .putBoolean(PREF_CONSTRUCTORS, options.includeConstructors)
                .putBoolean(PREF_STATIC_INIT, options.includeStaticInitializers)
                .putBoolean(PREF_SKIP_LIBRARIES, options.skipLibraries)
                .putBoolean(PREF_SYNTHETIC, options.includeSynthetic)
                .putBoolean(PREF_EXIT, options.logExit)
                .putBoolean(PREF_ARGUMENTS, options.logArguments)
                .putBoolean(PREF_RETURN_VALUES, options.logReturnValues)
                .putBoolean(PREF_FIELD_READS, options.logFieldReads)
                .putBoolean(PREF_FIELD_WRITES, options.logFieldWrites)
                .putString(PREF_LEVEL, options.logLevel)
                .putString(PREF_OUTPUT_MODE, options.outputMode)
                .putString(PREF_LOG_PATH, options.logFilePath)
                .apply();
    }

    private static void refresh(ReHost context) {
        context.uiHandler().post(() -> {
            try {
                context.refreshAllPanes();
            } catch (Exception ignored) {
            }
        });
    }
}
