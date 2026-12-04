package io.github.abdurazaaqmohammed.feature.apk.privacy;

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
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.reandroid.apk.APKLogger;

import modder.hub.dexeditor.views.FastScrollerRecyclerView;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Interactive dialog displaying the Privacy & Invasiveness Audit report,
 * threat taxonomy, root requirement badges, and surgical sanitization pipeline.
 */
public final class PrivacyAuditDialog {

    private PrivacyAuditDialog() {}

    public static void showForApk(MainActivity context, File apkFile, String fileName) {
        if (apkFile == null || !apkFile.isFile()) return;

        ProgressManager pm = new ProgressManager(context, true).show();
        pm.setText("Auditing APK privacy...");

        io.github.abdurazaaqmohammed.util.misc.AppExecutors.io().execute(() -> {
            try {
                PrivacyAuditReport report = PrivacyScannerEngine.scanApk(apkFile);
                io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(context, () -> {
                    pm.dismiss();
                    if (report.threats.isEmpty()) {
                        Extensions.showMessage(context, context.getString(R.string.privacy_no_threats));
                        return;
                    }
                    displayDialog(context, apkFile, report);
                });
            } catch (Exception e) {
                io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(context, () -> {
                    pm.dismiss();
                    new ErrorUtil(context).showError(e);
                });
            }
        });
    }

    private static void displayDialog(MainActivity context, File apkFile, PrivacyAuditReport report) {
        int pad = Extensions.dp2px(context, 16);
        int padSmall = Extensions.dp2px(context, 8);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, padSmall, pad, padSmall);

        // Header: Risk Score banner
        LinearLayout scoreBox = new LinearLayout(context);
        scoreBox.setOrientation(LinearLayout.VERTICAL);
        scoreBox.setPadding(padSmall, padSmall, padSmall, padSmall);

        int riskColor = switch (report.getRiskLevel()) {
            case CRITICAL -> Color.parseColor("#D32F2F"); // Red
            case HIGH -> Color.parseColor("#F57C00");     // Orange
            case MODERATE -> Color.parseColor("#FBC02D"); // Yellow
            case LOW -> Color.parseColor("#388E3C");      // Green
        };

        TextView scoreTitle = new TextView(context);
        scoreTitle.setText(String.format("Invasiveness Risk Score: %d/100 (%s)",
                report.overallScore, report.getRiskLevel().name()));
        scoreTitle.setTextSize(17);
        scoreTitle.setTypeface(Typeface.DEFAULT_BOLD);
        scoreTitle.setTextColor(riskColor);
        scoreBox.addView(scoreTitle);

        TextView statsSummary = new TextView(context);
        statsSummary.setText(String.format(
                "• %s\n• %s\n• %s\n• %s",
                context.getString(R.string.privacy_hw_score, report.hardwareScore),
                context.getString(R.string.privacy_track_score, report.trackerScore),
                context.getString(R.string.privacy_surv_score, report.surveillanceScore),
                context.getString(R.string.privacy_log_score, report.logLeakScore)
        ));
        statsSummary.setTextSize(13);
        statsSummary.setPadding(0, padSmall, 0, 0);
        scoreBox.addView(statsSummary);

        root.addView(scoreBox);
        root.addView(createDivider(context));

        // Mode Selection
        TextView modeHeader = new TextView(context);
        modeHeader.setText("Sanitization Mode:");
        modeHeader.setTextSize(14);
        modeHeader.setTypeface(Typeface.DEFAULT_BOLD);
        modeHeader.setPadding(0, padSmall, 0, padSmall / 2);
        root.addView(modeHeader);

        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        String savedModeName = settings.getString("privacy_mode", SanitizationMode.STANDARD.name());
        SanitizationMode initialMode;
        try {
            initialMode = SanitizationMode.valueOf(savedModeName);
        } catch (Exception ignored) {
            initialMode = SanitizationMode.STANDARD;
        }

        final SanitizationMode[] selectedMode = new SanitizationMode[]{initialMode};

        RadioGroup modeGroup = new RadioGroup(context);
        modeGroup.setOrientation(LinearLayout.VERTICAL);

        MaterialRadioButton rbStandard = new MaterialRadioButton(context);
        rbStandard.setId(View.generateViewId());
        rbStandard.setText(createModeSpan(
                context.getString(R.string.privacy_mode_standard_title),
                context.getString(R.string.privacy_mode_standard_desc)
        ));
        rbStandard.setPadding(padSmall, padSmall / 2, 0, padSmall / 2);

        MaterialRadioButton rbAggressive = new MaterialRadioButton(context);
        rbAggressive.setId(View.generateViewId());
        rbAggressive.setText(createModeSpan(
                context.getString(R.string.privacy_mode_aggressive_title),
                context.getString(R.string.privacy_mode_aggressive_desc)
        ));
        rbAggressive.setPadding(padSmall, padSmall / 2, 0, padSmall / 2);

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
        root.addView(createDivider(context));

        // Threats Header + Quick Top / Bottom Jump Controls
        LinearLayout threatsHeaderRow = new LinearLayout(context);
        threatsHeaderRow.setOrientation(LinearLayout.HORIZONTAL);
        threatsHeaderRow.setGravity(Gravity.CENTER_VERTICAL);
        threatsHeaderRow.setPadding(0, padSmall / 2, 0, padSmall / 2);

        TextView threatsHeader = new TextView(context);
        threatsHeader.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        threatsHeader.setText(String.format("Detected Threats & Invasiveness Capabilities (%d):", report.threats.size()));
        threatsHeader.setTextSize(14);
        threatsHeader.setTypeface(Typeface.DEFAULT_BOLD);
        threatsHeaderRow.addView(threatsHeader);

        final int maxListHeight = Math.max(
                Extensions.dp2px(context, 140),
                (int) (context.getResources().getDisplayMetrics().heightPixels * 0.40f));
        FastScrollerRecyclerView threatsList = new FastScrollerRecyclerView(context) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                super.onMeasure(widthSpec,
                        MeasureSpec.makeMeasureSpec(maxListHeight, MeasureSpec.AT_MOST));
            }
        };
        threatsList.setLayoutManager(new LinearLayoutManager(context));
        threatsList.setAlwaysShowScroller(true);
        threatsList.setTrackVisible(true);
        threatsList.setAdapter(new ThreatsAdapter(context, report.threats, padSmall));

        if (report.threats.size() > 6) {
            ImageButton topBtn = createJumpButton(
                    context, R.drawable.ic_arrow_up_mt, R.string.top,
                    () -> {
                        threatsList.scrollToPosition(0);
                        threatsList.peekScroller();
                    });
            ImageButton bottomBtn = createJumpButton(
                    context, R.drawable.ic_arrow_down_mt, R.string.bottom,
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

        root.addView(createDivider(context));

        // Auto-sign option (kept pinned outside the virtualized list for instant access)
        MaterialCheckBox autosign = new MaterialCheckBox(context);
        final boolean[] sign = new boolean[]{settings.getBoolean("autosign", true)};
        autosign.setText("Auto-sign output APK after sanitization");
        autosign.setChecked(sign[0]);
        autosign.setOnCheckedChangeListener((bv, checked) -> {
            sign[0] = checked;
            settings.edit().putBoolean("autosign", checked).apply();
        });
        root.addView(autosign);

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.privacy_audit_title)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.privacy_sanitize_btn, (d, w) -> {
                    settings.edit().putString("privacy_mode", selectedMode[0].name()).apply();
                    sanitizeAndSave(context, apkFile, report, sign[0], selectedMode[0]);
                })
                .show();
    }

    private static ImageButton createJumpButton(
            MainActivity context, int iconRes, int descRes, Runnable action) {
        int size = Extensions.dp2px(context, 36);
        int pad = Extensions.dp2px(context, 6);
        ImageButton btn = new ImageButton(context);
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
        private final MainActivity context;
        private final List<DetectedThreat> threats;
        private final int padSmall;

        ThreatsAdapter(MainActivity context, List<DetectedThreat> threats, int padSmall) {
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

            MaterialCheckBox cb = new MaterialCheckBox(context);
            row.addView(cb);

            LinearLayout textCol = new LinearLayout(context);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
            textCol.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(context);
            title.setTextSize(14);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            textCol.addView(title);

            TextView desc = new TextView(context);
            desc.setTextSize(12);
            textCol.addView(desc);

            row.addView(textCol);
            return new Holder(row, cb, title, desc);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            DetectedThreat threat = threats.get(position);
            holder.title.setText(String.format("%s %s", threat.getRootBadge(), threat.title));
            holder.desc.setText(String.format("%s (%d occurrences)", threat.description, threat.occurrences));
            holder.cb.setOnCheckedChangeListener(null);
            holder.cb.setChecked(threat.selectedForExcision);
            holder.cb.setOnCheckedChangeListener((btn, isChecked) -> threat.selectedForExcision = isChecked);
            holder.itemView.setOnClickListener(v -> holder.cb.toggle());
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

    private static void sanitizeAndSave(MainActivity context, File apkFile, PrivacyAuditReport report, boolean doSign, SanitizationMode selectedMode) {
        PrivacyOptions options = (selectedMode == SanitizationMode.AGGRESSIVE)
                ? PrivacyOptions.aggressive()
                : PrivacyOptions.standard();

        if (!isAnySelected(report.threats, DetectedThreat.Category.LOG_LEAK)) {
            options.stripLogging = false;
        }
        if (!isAnySelected(report.threats, DetectedThreat.Category.HARDWARE_FINGERPRINT)) {
            options.emptyTelephonyIds = false;
            options.neutralizeAdIds = false;
            options.blankAndroidId = false;
            options.blankHardwareSerial = false;
            options.blankWifiMac = false;
        }
        if (!isAnySelected(report.threats, DetectedThreat.Category.SURVEILLANCE)) {
            options.maskDeveloperMode = false;
        }
        if (!isAnySelected(report.threats, DetectedThreat.Category.TRACKER_SDK)) {
            options.sinkholeTelemetryDomains = false;
            options.neutralizeBackgroundWorkers = false;
        }

        File outFile = FileUtils.getUnusedFile(new File(apkFile.getParentFile(),
                FilenameUtils.getBaseName(apkFile.getName()) + "_sanitized.apk"));

        SignWrapper[] wrapper = new SignWrapper[1];

        Runnable doSanitize = () -> {
            ProgressManager pm = new ProgressManager(context, true).show();
            APKLogger logger = pm.getLogger();
            io.github.abdurazaaqmohammed.util.misc.AppExecutors.io().execute(() -> {
                try {
                    pm.setText("Sanitizing DEX bytecode...");
                    PrivacyAuditReport auditResult = PrivacyBytecodeEngine.sanitizeApkWithAudit(apkFile, outFile, options, logger);
                    PrivacyStats stats = (auditResult != null && auditResult.getSanitizationStats() != null)
                            ? auditResult.getSanitizationStats()
                            : new PrivacyStats();

                    if (doSign && wrapper[0] != null) {
                        pm.setText("Signing sanitized APK...");
                        wrapper[0].signApk(outFile);
                    }

                    pm.dismiss();
                    io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(context, () -> {
                        Extensions.showMessage(context, context.getString(
                                R.string.privacy_done, stats.totalMutations()));
                        context.refreshAllPanes();
                    });
                } catch (Exception e) {
                    pm.dismiss();
                    io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(context,
                            () -> new ErrorUtil(context).showError(e));
                }
            });
        };

        if (doSign) {
            SignWrapper.requireAuth(context, sw -> {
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

    private static boolean isAnySelected(List<DetectedThreat> threats, DetectedThreat.Category category) {
        for (DetectedThreat t : threats) {
            if (t.category == category && t.selectedForExcision) return true;
        }
        return false;
    }

    private static View createDivider(MainActivity context) {
        View v = new View(context);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Extensions.dp2px(context, 1)));
        v.setBackgroundColor(MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOutlineVariant, 0x33888888));
        int m = Extensions.dp2px(context, 8);
        ((LinearLayout.LayoutParams) v.getLayoutParams()).setMargins(0, m, 0, m);
        return v;
    }
}
