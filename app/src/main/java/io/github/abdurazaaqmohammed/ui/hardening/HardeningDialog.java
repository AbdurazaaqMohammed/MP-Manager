package io.github.abdurazaaqmohammed.ui.hardening;
import io.github.abdurazaaqmohammed.feature.hardening.DexDebugGuard;
import io.github.abdurazaaqmohammed.feature.hardening.ApkHardener;
import io.github.abdurazaaqmohammed.feature.hardening.DexControlFlowObfuscator;
import io.github.abdurazaaqmohammed.feature.hardening.StringEncryptor;
import io.github.abdurazaaqmohammed.feature.hardening.ManifestHardening;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Future;

import io.github.codehasan.colorpicker.extensions.Extensions;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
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

        MaterialCheckBox encryptStrings = rule(context, R.string.hardening_rule_encrypt_strings);
        encryptStrings.setChecked(false);
        encryptStrings.setPadding(0, Math.round(8 * density), 0, 0);
        root.addView(encryptStrings);

        MaterialCheckBox addBranches = rule(context, R.string.hardening_rule_control_flow);
        addBranches.setChecked(false);
        addBranches.setPadding(0, Math.round(4 * density), 0, 0);
        root.addView(addBranches);

        MaterialCheckBox debugGuard = rule(context, R.string.hardening_rule_debug_guard);
        debugGuard.setChecked(false);
        debugGuard.setPadding(0, Math.round(4 * density), 0, 0);
        root.addView(debugGuard);

        MaterialCheckBox sign = rule(context, R.string.hardening_sign_after);
        sign.setPadding(0, Math.round(8 * density), 0, 0);
        root.addView(sign);

        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // measurement instead, respecting the space left by the title/actions.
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
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Material's default portrait background insets (80dp top/bottom) eat
        // most of a short window before the title/actions get any room. Use
        // the 24dp insets Material itself uses for land/small configurations.
        int backgroundInset = Extensions.dp2px(context, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        builder.setTitle(R.string.hardening_title)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.hardening_apply, (dialog, which) -> {
                    Set<ManifestHardening.Rule> rules = EnumSet.noneOf(ManifestHardening.Rule.class);
                    if (debuggable.isChecked()) rules.add(ManifestHardening.Rule.DEBUGGABLE);
                    if (testOnly.isChecked()) rules.add(ManifestHardening.Rule.TEST_ONLY);
                    if (allowBackup.isChecked()) rules.add(ManifestHardening.Rule.ALLOW_BACKUP);
                    if (cleartext.isChecked()) rules.add(ManifestHardening.Rule.CLEARTEXT);
                    if (rules.isEmpty() && !encryptStrings.isChecked()
                            && !addBranches.isChecked() && !debugGuard.isChecked()) {
                        MpFeedback.show(activity,
                                activity.getString(R.string.hardening_no_changes), null);
                        return;
                    }
                    run(activity, apk, rules, encryptStrings.isChecked(),
                            addBranches.isChecked(), debugGuard.isChecked(),
                            sign.isChecked(), onApplied);
                });
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        // The inflated alert title bypasses the activity inflater Factory2
        // (it inflates through the dialog context), so apply the app font
        // explicitly like the programmatic intro above. No-op without one.
        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title != null) AppFont.applyTo(title);
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static MaterialCheckBox rule(Context context, int labelRes) {
        return MpFields.checkBox(context, context.getString(labelRes), true, null);
    }

    private static void run(AppCompatActivity activity, File apk, Set<ManifestHardening.Rule> rules,
                            boolean encryptStrings, boolean addBranches, boolean debugGuard,
                            boolean signAfter,
                            Runnable onApplied) {
        File output = hardenedSibling(apk);
        int totalStages = Math.max(1,
                (encryptStrings ? 1 : 0) + (addBranches ? 1 : 0) + (debugGuard ? 1 : 0) + (rules.isEmpty() ? 0 : 1));
        ProgressManager progress = new ProgressManager(activity, false)
                .setOperation(R.string.hardening_working)
                .setCancellable(true)
                .setHideable(true)
                .setProgress(0, totalStages)
                .setFile(apk.getName())
                .setText(activity.getString(R.string.hardening_working))
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File encryptedDex = null;
            File branchDex = null;
            File guardDex = null;
            int stage = 0;
            try {
                File source = apk;
                int encrypted = 0;
                int serializationSkippedDex = 0;
                int paddedMethods = 0;
                boolean guardPlaced = false;
                if (encryptStrings) {
                    progress.control().checkpoint();
                    encryptedDex = new File(activity.getCacheDir(),
                            "strings-" + System.nanoTime() + ".apk");
                    StringEncryptor.Result strings = StringEncryptor.apply(apk, encryptedDex, null);
                    serializationSkippedDex = strings.serializationSkippedDex();
                    if (strings.output() != null) {
                        source = strings.output();
                        encrypted = strings.encrypted();
                    }
                    progress.setProgress(++stage, totalStages);
                }
                if (addBranches) {
                    progress.control().checkpoint();
                    branchDex = new File(activity.getCacheDir(),
                            "branches-" + System.nanoTime() + ".apk");
                    DexControlFlowObfuscator.Result branches =
                            DexControlFlowObfuscator.apply(source, branchDex);
                    if (branches.output() != null) {
                        source = branches.output();
                        paddedMethods = branches.methods();
                    }
                    progress.setProgress(++stage, totalStages);
                }
                if (debugGuard) {
                    progress.control().checkpoint();
                    guardDex = new File(activity.getCacheDir(),
                            "guard-" + System.nanoTime() + ".apk");
                    try {
                        String appType = ApkHardener.applicationClassType(source);
                        DexDebugGuard.Result guard =
                                DexDebugGuard.apply(source, guardDex, appType);
                        if (guard.output() != null) {
                            source = guard.output();
                            guardPlaced = true;
                        }
                    } catch (Exception guardFailure) {
                        // The guard is optional: a manifest that cannot be
                        // resolved degrades to no-guard instead of failing
                        // the string/manifest work chained around it.
                        guardPlaced = false;
                    }
                    progress.setProgress(++stage, totalStages);
                }

                progress.control().checkpoint();
                ApkHardener.Result manifest = rules.isEmpty()
                        ? null : ApkHardener.apply(activity, source, rules, output);
                progress.control().checkpoint();
                boolean wrote;
                File written;
                int manifestChanges;
                if (manifest != null && manifest.output() != null) {
                    wrote = true;
                    written = manifest.output();
                    manifestChanges = manifest.plan() == null ? 0 : manifest.plan().changes().size();
                } else if (encrypted > 0 || paddedMethods > 0 || guardPlaced) {
                    java.nio.file.Files.move(source.toPath(), output.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    wrote = true;
                    written = output;
                    manifestChanges = 0;
                } else {
                    wrote = false;
                    written = null;
                    manifestChanges = 0;
                }
                progress.setProgress(totalStages, totalStages);
                String message;
                String skippedMessage = serializationSkippedDex == 0 ? null : activity.getString(
                        R.string.hardening_strings_serialization_skipped, serializationSkippedDex);
                if (!wrote && skippedMessage != null) {
                    message = skippedMessage;
                } else if (!wrote) {
                    message = activity.getString(R.string.hardening_no_changes);
                } else {
                    java.util.List<String> parts = new java.util.ArrayList<>();
                    if (encrypted > 0) {
                        parts.add(activity.getString(R.string.hardening_count_strings, encrypted));
                    }
                    if (paddedMethods > 0) {
                        parts.add(activity.getString(R.string.hardening_count_branches, paddedMethods));
                    }
                    if (guardPlaced) {
                        parts.add(activity.getString(R.string.hardening_count_guard));
                    }
                    if (manifestChanges > 0) {
                        parts.add(activity.getString(R.string.hardening_count_manifest, manifestChanges));
                    }
                    message = activity.getString(R.string.hardening_done_parts,
                            written.getName(), android.text.TextUtils.join(", ", parts));
                }
                if (wrote && skippedMessage != null) message += "\n" + skippedMessage;
                String feedback = message;
                File result = written;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    MpFeedback.show(activity, feedback, null);
                    if (result != null) {
                        if (onApplied != null) onApplied.run();
                        if (signAfter) {
                            SignatureKeyDialog.show(activity, result, false);
                        }
                    }
                });
            } catch (OutOfMemoryError oom) {
                //noinspection ResultOfMethodCallIgnored
                output.delete();
                System.gc();
                AppExecutors.runOnUiIfAlive(activity, () -> new ErrorUtil(activity).showError(
                        new OutOfMemoryError(activity.getString(R.string.out_of_memory_operation))));
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || progress.isCancelling()) {
                    //noinspection ResultOfMethodCallIgnored
                    output.delete();
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            MpFeedback.show(activity, activity.getString(R.string.cancelled), null));
                    return;
                }
                AppExecutors.runOnUiIfAlive(activity, () ->
                        new ErrorUtil(activity).showError(e));
            } finally {
                progress.onFinished();
                progress.dismiss();
                if (encryptedDex != null) {
                    //noinspection ResultOfMethodCallIgnored
                    encryptedDex.delete();
                }
                if (branchDex != null) {
                    //noinspection ResultOfMethodCallIgnored
                    branchDex.delete();
                }
                if (guardDex != null) {
                    //noinspection ResultOfMethodCallIgnored
                    guardDex.delete();
                }
            }
        });
        progress.bindFuture(future);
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
