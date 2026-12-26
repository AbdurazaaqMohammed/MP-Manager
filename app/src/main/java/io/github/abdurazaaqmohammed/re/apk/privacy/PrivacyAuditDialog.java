package io.github.abdurazaaqmohammed.re.apk.privacy;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.reandroid.apk.APKLogger;

import io.github.abdurazaaqmohammed.ui.editor.dex.views.FastScrollerRecyclerView;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Interactive dialog displaying the Privacy & Invasiveness Audit report,
 * threat taxonomy, root requirement badges, and surgical sanitization pipeline.
 */
public final class PrivacyAuditDialog {

    private PrivacyAuditDialog() {}

    private static void feedback(ReHost activity, CharSequence message) {
        if (activity == null) return;
        android.app.Activity host = (android.app.Activity) activity.context();
        if (host.isFinishing() || host.isDestroyed()) return;
        MpFeedback.show(host, message, host.findViewById(R.id.bottomBar));
    }

    private static void feedback(ReHost activity,
                                 @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.context().getString(resId));
    }

    public static void showForApk(ReHost context, File apkFile, String fileName) {
        if (apkFile == null || !apkFile.isFile()) return;

        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                .setOperation(R.string.privacy_audit_title)
                .setFile(fileName)
                .setControllable(true)
                .show();
        pm.setText(context.context().getString(R.string.privacy_auditing));

        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                PrivacyAuditReport report = PrivacyScannerEngine.scanApk(apkFile, pm.control()::checkpoint,
                        (done, total, stage) -> {
                            int safeTotal = Math.max(1, total);
                            pm.setProgress(done, safeTotal);
                            pm.setItems(done, safeTotal);
                            if (stage != null) pm.setFile(stage);
                        });
                AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> {
                    if (report.threats.isEmpty()) {
                        feedback(context, context.context().getString(R.string.privacy_no_threats));
                        return;
                    }
                    displayDialog(context, apkFile, report);
                });
            } catch (Throwable t) {
                if (!TransferCancelledException.isCancellation(t) && !pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> new ErrorUtil((android.app.Activity) context.context()).showError(t));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void displayDialog(ReHost context, File apkFile, PrivacyAuditReport report) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context.context());
        Context dialogContext = builder.getContext();
        int pad = Extensions.dp2px(dialogContext, 16);
        int padSmall = Extensions.dp2px(dialogContext, 8);

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, padSmall, pad, padSmall);

        // Header: Risk Score banner
        LinearLayout scoreBox = new LinearLayout(dialogContext);
        scoreBox.setOrientation(LinearLayout.VERTICAL);
        scoreBox.setPadding(padSmall, padSmall, padSmall, padSmall);

        int riskColor = switch (report.getRiskLevel()) {
            case CRITICAL -> MaterialColors.getColor(dialogContext,
                    com.google.android.material.R.attr.colorError, 0xFFD32F2F);
            case HIGH -> MaterialColors.getColor(dialogContext,
                    com.google.android.material.R.attr.colorError, 0xFFF57C00);
            case MODERATE -> MaterialColors.getColor(dialogContext,
                    com.google.android.material.R.attr.colorTertiary, 0xFFFBC02D);
            case LOW -> MaterialColors.getColor(dialogContext,
                    com.google.android.material.R.attr.colorPrimary, 0xFF388E3C);
        };

        TextView scoreTitle = new TextView(dialogContext);
        scoreTitle.setText(String.format(Locale.ROOT, "Invasiveness Risk Score: %d/100 (%s)",
                report.overallScore, report.getRiskLevel().name()));
        scoreTitle.setTextSize(17);
        scoreTitle.setTypeface(Typeface.DEFAULT_BOLD);
        scoreTitle.setTextColor(riskColor);
        AppFont.applyTo(scoreTitle);
        scoreBox.addView(scoreTitle);

        TextView statsSummary = new TextView(dialogContext);
        statsSummary.setText(String.format(Locale.ROOT,
                "• %s\n• %s\n• %s\n• %s",
                context.context().getString(R.string.privacy_hw_score, report.hardwareScore),
                context.context().getString(R.string.privacy_track_score, report.trackerScore),
                context.context().getString(R.string.privacy_surv_score, report.surveillanceScore),
                context.context().getString(R.string.privacy_log_score, report.logLeakScore)
        ));
        statsSummary.setTextSize(13);
        statsSummary.setPadding(0, padSmall, 0, 0);
        AppFont.applyTo(statsSummary);
        scoreBox.addView(statsSummary);

        root.addView(scoreBox);
        root.addView(createDivider(dialogContext));

        // Mode Selection
        TextView modeHeader = new TextView(dialogContext);
        modeHeader.setText("Sanitization Mode:");
        modeHeader.setTextSize(14);
        modeHeader.setTypeface(Typeface.DEFAULT_BOLD);
        modeHeader.setPadding(0, padSmall, 0, padSmall / 2);
        AppFont.applyTo(modeHeader);
        root.addView(modeHeader);

        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context.context());
        String savedModeName = settings.getString("privacy_mode", SanitizationMode.STANDARD.name());
        SanitizationMode initialMode;
        try {
            initialMode = SanitizationMode.valueOf(savedModeName);
        } catch (Exception ignored) {
            initialMode = SanitizationMode.STANDARD;
        }

        final SanitizationMode[] selectedMode = new SanitizationMode[]{initialMode};

        RadioGroup modeGroup = new RadioGroup(dialogContext);
        modeGroup.setOrientation(LinearLayout.VERTICAL);

        MaterialRadioButton rbStandard = new MaterialRadioButton(dialogContext);
        rbStandard.setMinimumHeight(Extensions.dp2px(dialogContext, 48));
        rbStandard.setId(View.generateViewId());
        rbStandard.setText(createModeSpan(
                context.context().getString(R.string.privacy_mode_standard_title),
                context.context().getString(R.string.privacy_mode_standard_desc)
        ));
        rbStandard.setPaddingRelative(padSmall, padSmall / 2, 0, padSmall / 2);
        AppFont.applyTo(rbStandard);

        MaterialRadioButton rbAggressive = new MaterialRadioButton(dialogContext);
        rbAggressive.setMinimumHeight(Extensions.dp2px(dialogContext, 48));
        rbAggressive.setId(View.generateViewId());
        rbAggressive.setText(createModeSpan(
                context.context().getString(R.string.privacy_mode_aggressive_title),
                context.context().getString(R.string.privacy_mode_aggressive_desc)
        ));
        rbAggressive.setPaddingRelative(padSmall, padSmall / 2, 0, padSmall / 2);
        AppFont.applyTo(rbAggressive);

        modeGroup.addView(rbStandard);
        modeGroup.addView(rbAggressive);

        if (initialMode == SanitizationMode.AGGRESSIVE) {
            rbAggressive.setChecked(true);
        } else {
            rbStandard.setChecked(true);
        }

        modeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            SanitizationMode mode = (checkedId == rbAggressive.getId())
                    ? SanitizationMode.AGGRESSIVE
                    : SanitizationMode.STANDARD;
            selectedMode[0] = mode;
            settings.edit().putString("privacy_mode", mode.name()).apply();
        });

        root.addView(modeGroup);
        root.addView(createDivider(dialogContext));

        // Threats Header + Quick Top / Bottom Jump Controls
        LinearLayout threatsHeaderRow = new LinearLayout(dialogContext);
        threatsHeaderRow.setOrientation(LinearLayout.HORIZONTAL);
        threatsHeaderRow.setGravity(Gravity.CENTER_VERTICAL);
        threatsHeaderRow.setPadding(0, padSmall / 2, 0, padSmall / 2);

        TextView threatsHeader = new TextView(dialogContext);
        threatsHeader.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        threatsHeader.setText(String.format(Locale.ROOT, "Detected Threats & Invasiveness Capabilities (%d):", report.threats.size()));
        threatsHeader.setTextSize(14);
        threatsHeader.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(threatsHeader);
        threatsHeaderRow.addView(threatsHeader);

        for (DetectedThreat threat : report.threats) {
            if (!isStaticExcisable(threat)) {
                threat.selectedForExcision = false;
            }
        }

        final int maxListHeight = Math.max(
                Extensions.dp2px(dialogContext, 140),
                (int) (dialogContext.getResources().getDisplayMetrics().heightPixels * 0.40f));
        FastScrollerRecyclerView threatsList = new FastScrollerRecyclerView(dialogContext) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                super.onMeasure(widthSpec,
                        MeasureSpec.makeMeasureSpec(maxListHeight, MeasureSpec.AT_MOST));
            }
        };
        threatsList.setLayoutManager(new LinearLayoutManager(dialogContext));
        threatsList.setAlwaysShowScroller(true);
        threatsList.setTrackVisible(true);
        threatsList.setAdapter(new ThreatsAdapter(dialogContext, report.threats, padSmall));

        if (report.threats.size() > 6) {
            ImageButton topBtn = createJumpButton(
                    dialogContext, R.drawable.ic_arrow_up_mt, R.string.top,
                    () -> {
                        threatsList.scrollToPosition(0);
                        threatsList.peekScroller();
                    });
            ImageButton bottomBtn = createJumpButton(
                    dialogContext, R.drawable.ic_arrow_down_mt, R.string.bottom,
                    () -> {
                        threatsList.scrollToPosition(report.threats.size() - 1);
                        threatsList.peekScroller();
                    });
            threatsHeaderRow.addView(topBtn);
            threatsHeaderRow.addView(bottomBtn);
        }

        root.addView(threatsHeaderRow);
        root.addView(threatsList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        threatsList.post(threatsList::peekScroller);

        final boolean hasAnyExcisable = hasAnyExcisable(report.threats);

        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // measurement instead, respecting the space left by the title/actions.
        NestedScrollView scrollView = new NestedScrollView(dialogContext) {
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
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scrollView.setFillViewport(false);
        scrollView.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        builder.setBackgroundInsetTop(Extensions.dp2px(dialogContext, 24))
                .setBackgroundInsetBottom(Extensions.dp2px(dialogContext, 24));
        builder.setTitle(R.string.privacy_audit_title)
                .setView(scrollView);

        final boolean[] sign = new boolean[]{settings.getBoolean("autosign", true)};

        if (hasAnyExcisable) {
            root.addView(createDivider(dialogContext));

            // Auto-sign option (kept pinned outside the virtualized list for instant access)
            MaterialCheckBox autosign = MpFields.checkBox(dialogContext,
                    "Auto-sign output APK after sanitization", sign[0], checked -> {
                        sign[0] = checked;
                        settings.edit().putBoolean("autosign", checked).apply();
                    });
            root.addView(autosign);

            // Listener is (re)installed via setOnShowListener-style button override below so
            // "select at least one threat" keeps the dialog open instead of dismissing it.
            builder.setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.privacy_sanitize_btn, null);
        } else {
            builder.setPositiveButton(android.R.string.ok, null);
        }

        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        if (dialog != null) {
            applyChrome(dialog);
            if (hasAnyExcisable) {
                // Override via setOnShowListener: showHorizontal already showed the dialog, so
                // also install now; on any re-show the listener reinstalls. The overridden
                // click handler keeps the dialog open when nothing is selected.
                Runnable installPositive = () -> {
                    if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                            if (!hasAnySelected(report.threats)) {
                                feedback(context, context.context().getString(R.string.privacy_nothing_selected));
                                return;
                            }
                            settings.edit().putString("privacy_mode", selectedMode[0].name()).apply();
                            dialog.dismiss();
                            sanitizeAndSave(context, apkFile, report, sign[0], selectedMode[0]);
                        });
                    }
                };
                dialog.setOnShowListener(d -> installPositive.run());
                installPositive.run();
            }
        }
    }

    private static ImageButton createJumpButton(
            Context context, int iconRes, int descRes, Runnable action) {
        int size = Extensions.dp2px(context, 48);
        int pad = Extensions.dp2px(context, 6);
        ImageButton btn = new ImageButton(context);
        btn.setMinimumHeight(size);
        btn.setMinimumWidth(size);
        btn.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        btn.setPadding(pad, pad, pad, pad);
        btn.setImageResource(iconRes);
        btn.setContentDescription(context.getString(descRes));
        btn.setColorFilter(MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSurface, Color.GRAY));
        TypedValue out = new TypedValue();
        if (context.getTheme().resolveAttribute(
                android.R.attr.selectableItemBackgroundBorderless, out, true)) {
            btn.setBackgroundResource(out.resourceId);
        }
        btn.setOnClickListener(v -> action.run());
        return btn;
    }

    private static final class ThreatsAdapter
            extends RecyclerView.Adapter<ThreatsAdapter.Holder> {
        private final Context context;
        private final List<DetectedThreat> threats;
        private final int padSmall;

        ThreatsAdapter(Context context, List<DetectedThreat> threats, int padSmall) {
            this.context = context;
            this.threats = threats;
            this.padSmall = padSmall;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(context);
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, padSmall / 2, Extensions.dp2px(context, 10), padSmall / 2);

            MaterialCheckBox cb = MpFields.checkBox(context, null, false, null);
            row.addView(cb);

            LinearLayout textCol = new LinearLayout(context);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
            textCol.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(context);
            title.setTextSize(14);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            AppFont.applyTo(title);
            textCol.addView(title);

            TextView desc = new TextView(context);
            desc.setTextSize(12);
            AppFont.applyTo(desc);
            textCol.addView(desc);

            row.addView(textCol);
            return new Holder(row, cb, title, desc);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            DetectedThreat threat = threats.get(position);
            boolean excisable = isStaticExcisable(threat);
            String badge = excisable ? threat.getRootBadge() : (threat.requiresRoot ? "[Requires Root - Audit Only]" : "[Audit Only]");
            holder.title.setText(String.format(Locale.ROOT, "%s %s", badge, threat.title));
            holder.desc.setText(String.format(Locale.ROOT, "%s (%d occurrences)", threat.description, threat.occurrences));
            holder.cb.setOnCheckedChangeListener(null);
            holder.cb.setEnabled(excisable);
            holder.cb.setChecked(excisable && threat.selectedForExcision);
            if (excisable) {
                holder.cb.setOnCheckedChangeListener((btn, isChecked) -> threat.selectedForExcision = isChecked);
                holder.itemView.setOnClickListener(v -> holder.cb.toggle());
            } else {
                threat.selectedForExcision = false;
                holder.itemView.setOnClickListener(null);
            }
        }

        @Override
        public int getItemCount() {
            return threats.size();
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final MaterialCheckBox cb;
            final TextView title;
            final TextView desc;

            Holder(@NonNull View itemView, MaterialCheckBox cb, TextView title, TextView desc) {
                super(itemView);
                this.cb = cb;
                this.title = title;
                this.desc = desc;
            }
        }
    }

    private static void sanitizeAndSave(ReHost context, File apkFile, PrivacyAuditReport report, boolean doSign, SanitizationMode selectedMode) {
        // Consent model: options are built strictly from SELECTED (checked, excisable)
        // threats. Each engine flag is enabled only by a selected threat of its kind;
        // nothing is enabled by category alone beyond its kind, and audit-only findings
        // (tracker classes, DRM, root-required) enable nothing.
        PrivacyOptions options = PrivacyOptions.none();
        options.mode = selectedMode;
        for (DetectedThreat t : report.threats) {
            if (t == null || !isStaticExcisable(t) || !t.selectedForExcision) continue;
            String title = t.title == null ? "" : t.title.toLowerCase(Locale.ROOT);
            switch (t.category) {
                case LOG_LEAK -> options.stripLogging = true;
                case HARDWARE_FINGERPRINT -> {
                    if (title.contains("telephony")) options.emptyTelephonyIds = true;
                    if (title.contains("advertising id")) options.neutralizeAdIds = true;
                    if (title.contains("android id")) options.blankAndroidId = true;
                    if (title.contains("serial")) options.blankHardwareSerial = true;
                    if (title.contains("mac address") || title.contains("wifi")) options.blankWifiMac = true;
                }
                case SURVEILLANCE -> {
                    if (title.contains("developer mode") || title.contains("system property")) {
                        options.maskDeveloperMode = true;
                    }
                }
                case AI -> {
                    options.nullifyAiAssistants = true;
                    if (title.contains("eligibility")) options.stubAiEligibilityManagers = true;
                    if (title.contains("tab") || title.contains("ingress")) {
                        options.neutralizeAiTabIngress = true;
                        options.neutraliseAiTabIngress = true;
                    }
                }
                case DOMAIN -> {
                    if (title.contains("ai endpoint")) {
                        options.sinkholeAiDomains = true;
                    } else if (title.contains("telemetry endpoint")) {
                        options.sinkholeTelemetryDomains = true;
                    }
                }
                case WORKER -> {
                    options.neutralizeBackgroundWorkers = true;
                    if (title.contains("periodic")) options.suppressPeriodicWorkEnqueue = true;
                }
                case TRACKER_SDK -> {
                    // Audit-only finding: not selectable, enables no flag.
                }
            }
        }

        File outFile = FileUtils.getUnusedFile(new File(apkFile.getParentFile(),
                FilenameUtils.getBaseName(apkFile.getName()) + "_sanitized.apk"));

        SignWrapper[] wrapper = new SignWrapper[1];

        Runnable doSanitize = () -> {
            ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                    .setControllable(true)
                    .setProgress(0, 100)
                    .show();
            APKLogger logger = pm.getLogger(15, doSign ? 70 : 100);
            java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
                boolean signFailed = false;
                String signFailureDetail = "";
                try {
                    pm.control().checkpoint();
                    pm.setProgress(15, 100);
                    pm.setText("Sanitizing DEX bytecode...");
                    PrivacyAuditReport auditResult = PrivacyBytecodeEngine.sanitizeApkWithAudit(
                            apkFile, outFile, options, logger, pm.control()::checkpoint);
                    PrivacyStats stats = (auditResult != null && auditResult.getSanitizationStats() != null)
                            ? auditResult.getSanitizationStats()
                            : new PrivacyStats();

                    pm.setProgress(doSign ? 70 : 100, 100);
                    if (doSign && wrapper[0] != null && stats.totalMutations() > 0 && outFile.isFile()) {
                        // Checkpoint before signing: a cancel here keeps the unsigned
                        // output file and never signs it.
                        pm.control().checkpoint();
                        pm.setText("Signing sanitized APK...");
                        try {
                            wrapper[0].signApk(outFile, pm, 70, 100);
                        } catch (Throwable signErr) {
                            if (TransferCancelledException.isCancellation(signErr) || pm.isCancelling()) {
                                throw new TransferCancelledException("Operation cancelled");
                            }
                            // Keep the sanitized unsigned APK; report failure honestly below.
                            signFailed = true;
                            signFailureDetail = Exceptions.briefMessage(signErr);
                        }
                    }

                    if (signFailed) {
                        final String detail = signFailureDetail;
                        AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> {
                            feedback(context, context.context().getString(
                                    R.string.privacy_signing_failed_kept, detail,
                                    outFile.getAbsolutePath()));
                            context.refreshAllPanes();
                        });
                        return;
                    }
                    if (stats.totalMutations() == 0 || !outFile.isFile()) {
                        //noinspection ResultOfMethodCallIgnored
                        if (outFile.exists()) outFile.delete();
                        AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () ->
                                feedback(context, context.context().getString(R.string.privacy_no_mutations)));
                        return;
                    }
                    final int totalMutations = stats.totalMutations();
                    AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> {
                        String message = context.context().getString(R.string.privacy_done, totalMutations);
                        if (!doSign) {
                            message += " " + context.context().getString(
                                    R.string.privacy_unsigned_kept_at, outFile.getAbsolutePath());
                        }
                        feedback(context, message);
                        context.refreshAllPanes();
                    });
                } catch (Throwable t) {
                    if (TransferCancelledException.isCancellation(t) || pm.isCancelling()) {
                        // Cancelled during/after sanitize: keep any unsigned output,
                        // do not sign, do not delete, and do not claim success.
                        final String keptPath = outFile.isFile() ? outFile.getAbsolutePath() : null;
                        AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> {
                            feedback(context, keptPath != null
                                    ? context.context().getString(R.string.privacy_sanitize_cancelled_kept, keptPath)
                                    : context.context().getString(R.string.privacy_sanitize_cancelled));
                            if (keptPath != null) context.refreshAllPanes();
                        });
                    } else {
                        //noinspection ResultOfMethodCallIgnored
                        if (outFile.exists()) outFile.delete();
                        AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> new ErrorUtil((android.app.Activity) context.context()).showError(t));
                    }
                } finally {
                    logger.close();
                    pm.onFinished();
                    pm.dismiss();
                }
            });
            pm.bindFuture(future);
        };

        if (doSign) {
            SignWrapper.requireAuth((androidx.appcompat.app.AppCompatActivity) context.context(), sw -> {
                wrapper[0] = sw;
                doSanitize.run();
            });
        } else {
            doSanitize.run();
        }
    }

    private static CharSequence createModeSpan(String title, String desc) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(title);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append("\n");
        int descStart = sb.length();
        sb.append(desc);
        sb.setSpan(new RelativeSizeSpan(0.85f), descStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private static boolean isStaticExcisable(DetectedThreat t) {
        if (t == null || t.requiresRoot) return false;
        // Audit-only findings (e.g. tracker SDK classes) are listed but never selectable.
        if (t.excisionType == DetectedThreat.ExcisionType.AUDIT_ONLY
                || t.excisionType == DetectedThreat.ExcisionType.MANIFEST_STRIP) return false;
        if (t.title == null) return false;
        return !(t.title.startsWith("DRM / Widevine")
                || t.title.startsWith("Installed Packages Enumeration")
                || t.title.startsWith("Command Execution / Shell Probe"));
    }

    private static boolean hasAnyExcisable(List<DetectedThreat> threats) {
        for (DetectedThreat t : threats) {
            if (isStaticExcisable(t)) return true;
        }
        return false;
    }

    private static boolean hasAnySelected(List<DetectedThreat> threats) {
        for (DetectedThreat t : threats) {
            if (isStaticExcisable(t) && t.selectedForExcision) return true;
        }
        return false;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static void applyChrome(AlertDialog dialog) {
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static View createDivider(Context context) {
        View v = new View(context);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Extensions.dp2px(context, 1)));
        v.setBackgroundColor(MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOutlineVariant, 0x33888888));
        int m = Extensions.dp2px(context, 8);
        ((LinearLayout.LayoutParams) v.getLayoutParams()).setMargins(0, m, 0, m);
        return v;
    }
}
