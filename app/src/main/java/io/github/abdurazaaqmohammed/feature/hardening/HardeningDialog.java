package io.github.abdurazaaqmohammed.feature.hardening;

import android.content.Context;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/**
 * Hardening preview and runner for one APK. Shows the tightening rules with
 * checkboxes, writes a {@code -hardened.apk} sibling on apply and offers the
 * usual signing dialog for the result.
 */
public final class HardeningDialog {

    private HardeningDialog() {}

    public static void show(AppCompatActivity activity, File apk, Runnable onApplied) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context context = builder.getContext();
        float density = activity.getResources().getDisplayMetrics().density;
        int pad = Math.round(20 * density);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, Math.round(8 * density), pad, 0);

        TextView intro = new TextView(context);
        intro.setText(R.string.hardening_intro);
        intro.setTextSize(13);
        intro.setTextColor(MaterialColors.getColor(intro,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(intro);
        root.addView(intro);

        MaterialCheckBox debuggable = rule(context, R.string.hardening_rule_debuggable);
        MaterialCheckBox testOnly = rule(context, R.string.hardening_rule_test_only);
        MaterialCheckBox allowBackup = rule(context, R.string.hardening_rule_allow_backup);
        MaterialCheckBox cleartext = rule(context, R.string.hardening_rule_cleartext);
        root.addView(debuggable);
        root.addView(testOnly);
        root.addView(allowBackup);
        root.addView(cleartext);

        MaterialCheckBox sign = rule(context, R.string.hardening_sign_after);
        sign.setPadding(0, Math.round(8 * density), 0, 0);
        root.addView(sign);

        NestedScrollView scroll = new NestedScrollView(context);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        builder.setTitle(R.string.hardening_title)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.hardening_apply, (dialog, which) -> {
                    Set<ManifestHardening.Rule> rules = EnumSet.noneOf(ManifestHardening.Rule.class);
                    if (debuggable.isChecked()) rules.add(ManifestHardening.Rule.DEBUGGABLE);
                    if (testOnly.isChecked()) rules.add(ManifestHardening.Rule.TEST_ONLY);
                    if (allowBackup.isChecked()) rules.add(ManifestHardening.Rule.ALLOW_BACKUP);
                    if (cleartext.isChecked()) rules.add(ManifestHardening.Rule.CLEARTEXT);
                    if (rules.isEmpty()) {
                        MpFeedback.show(activity,
                                activity.getString(R.string.hardening_no_changes), null);
                        return;
                    }
                    run(activity, apk, rules, sign.isChecked(), onApplied);
                });
        DialogUtil.showHorizontal(builder);
    }

    private static MaterialCheckBox rule(Context context, int labelRes) {
        return MpFields.checkBox(context, context.getString(labelRes), true, null);
    }

    private static void run(AppCompatActivity activity, File apk, Set<ManifestHardening.Rule> rules,
                            boolean signAfter, Runnable onApplied) {
        File output = hardenedSibling(apk);
        ProgressManager progress = new ProgressManager(activity, true)
                .setText(activity.getString(R.string.hardening_working))
                .show();
        AppExecutors.io().execute(() -> {
            try {
                ApkHardener.Result result = ApkHardener.apply(activity, apk, rules, output);
                String message;
                if (result.output() == null) {
                    message = activity.getString(R.string.hardening_no_changes);
                } else {
                    message = activity.getString(R.string.hardening_done,
                            result.output().getName(), result.plan().changes().size());
                }
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    progress.dismiss();
                    MpFeedback.show(activity, message, null);
                    if (result.output() != null) {
                        if (onApplied != null) onApplied.run();
                        if (signAfter) {
                            SignatureKeyDialog.show(activity, result.output(), false);
                        }
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    progress.dismiss();
                    new ErrorUtil(activity).showError(e);
                });
            }
        });
    }

    /** {@code name.apk} becomes {@code name-hardened.apk}, with a counter if taken. */
    static File hardenedSibling(File apk) {
        String name = apk.getName();
        String base = name.toLowerCase(Locale.ROOT).endsWith(".apk")
                ? name.substring(0, name.length() - 4) : name;
        File dir = apk.getParentFile();
        File candidate = new File(dir, base + "-hardened.apk");
        int counter = 1;
        while (candidate.exists()) {
            candidate = new File(dir, base + "-hardened-" + counter + ".apk");
            counter++;
        }
        return candidate;
    }
}
