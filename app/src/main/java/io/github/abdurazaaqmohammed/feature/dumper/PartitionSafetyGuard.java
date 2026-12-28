/*
 * This file is part of MP Manager.
 *
 * MP Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Block partition and boot-image safety rules adapted from
 * OpenManager's DeadManProtectionManager (GPL-3.0, uamo11/OpenManager).
 */
package io.github.abdurazaaqmohammed.feature.dumper;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.CountDownTimer;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.privilege.api.SafetyPathResolver;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SafetyConfirmation;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Guards raw block-partition flashing and critical system/block filesystem image mounts with a
 * mandatory 5-second Material 3 safety countdown.
 */
public final class PartitionSafetyGuard {

    public static final String PREF_DEAD_MAN_ENABLED = "dead_man_protection_enabled";
    public static final int COUNTDOWN_SECONDS = 5;

    private static final Pattern BLOCK_DEVICE_PATTERN = Pattern.compile(
            "^/dev/(block/.*|mmcblk.*|sd[a-z].*|nvme.*|mtd.*|dm-.*|loop.*)$");

    private static final Pattern CRITICAL_PARTITION_NAME_PATTERN = Pattern.compile(
            "^(boot|init_boot|vendor_boot|recovery|vbmeta|vbmeta_system|vbmeta_vendor|dtbo|super|abl|xbl|xbl_config|tz|hyp|rpm|modem|dsp|persist|efs|userdata|metadata)(_[ab])?$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern CRITICAL_IMAGE_FILE_PATTERN = Pattern.compile(
            "^(boot|init_boot|vendor_boot|recovery|vbmeta|vbmeta_system|vbmeta_vendor|dtbo|super|abl|xbl|tz|hyp|rpm|modem)(_[ab])?\\.(img|elf|mbn|bin)$",
            Pattern.CASE_INSENSITIVE);

    private static final Set<String> PROTECTED_SYSTEM_PREFIXES = Set.of(
            "/system", "/system_ext", "/vendor", "/product", "/odm", "/oem",
            "/apex", "/boot", "/recovery", "/init_boot", "/vendor_boot",
            "/vendor_dlkm", "/system_dlkm", "/odm_dlkm", "/data/adb", "/data/system");

    public static final class PartitionRisk {
        public final boolean requiresCountdown;
        public final boolean criticalPartition;
        @NonNull
        public final String summary;
        @NonNull
        public final List<String> targets;

        public PartitionRisk(boolean requiresCountdown,
                             boolean criticalPartition,
                             @NonNull String summary,
                             @NonNull List<String> targets) {
            this.requiresCountdown = requiresCountdown;
            this.criticalPartition = criticalPartition;
            this.summary = summary;
            this.targets = Collections.unmodifiableList(new ArrayList<>(targets));
        }
    }

    private PartitionSafetyGuard() {
    }

    public static boolean isEnabled(@Nullable Context context) {
        if (context == null) return true;
        return ServiceLocator.get().uiStore().open(context.getPackageName() + "_preferences")
                .getBoolean(PREF_DEAD_MAN_ENABLED, true);
    }

    @NonNull
    public static PartitionRisk assessPartitionFlash(@NonNull List<String> blockPaths,
                                                      @Nullable String imagePath) {
        Set<String> targets = new LinkedHashSet<>();
        boolean critical = false;
        for (String bp : blockPaths) {
            if (bp == null || bp.trim().isEmpty()) continue;
            String norm = bp.trim();
            targets.add(norm);
            if (isBlockDevicePath(norm) || isCriticalPartitionPath(norm)) {
                critical = true;
            }
        }
        if (imagePath != null && !imagePath.trim().isEmpty()) {
            String normImg = imagePath.trim();
            targets.add(normImg);
            if (isCriticalBootImagePath(normImg)) critical = true;
        }
        String summary = critical
                ? "Writing directly to a raw block device or critical boot/system partition can permanently brick the device."
                : "Flashing a partition image overwrites raw storage blocks irreversibly.";
        return new PartitionRisk(true, critical || !blockPaths.isEmpty(), summary, new ArrayList<>(targets));
    }

    @NonNull
    public static PartitionRisk assessImageMount(@Nullable String imagePath) {
        if (imagePath == null || imagePath.trim().isEmpty()) {
            return new PartitionRisk(false, false, "", Collections.emptyList());
        }
        String norm = normalizePath(imagePath);
        if (isBlockDevicePath(norm)) {
            return new PartitionRisk(true, true,
                    "Mounting a raw block device (" + norm + ") exposes live partition contents.",
                    Collections.singletonList(norm));
        }
        if (isProtectedSystemPath(norm) || isCriticalBootImagePath(norm)) {
            return new PartitionRisk(true, true,
                    "Mounting a protected system or boot image (" + norm + ").",
                    Collections.singletonList(norm));
        }
        return new PartitionRisk(false, false, "", Collections.emptyList());
    }

    public static boolean isBlockDevicePath(@Nullable String path) {
        if (path == null) return false;
        return BLOCK_DEVICE_PATTERN.matcher(normalizePath(path)).matches();
    }

    public static boolean isCriticalPartitionPath(@Nullable String path) {
        if (path == null) return false;
        String norm = normalizePath(path);
        String leaf = norm.substring(norm.lastIndexOf('/') + 1);
        return CRITICAL_PARTITION_NAME_PATTERN.matcher(leaf).matches();
    }

    public static boolean isCriticalBootImagePath(@Nullable String path) {
        if (path == null) return false;
        String norm = normalizePath(path);
        String leaf = norm.substring(norm.lastIndexOf('/') + 1);
        return CRITICAL_IMAGE_FILE_PATTERN.matcher(leaf).matches();
    }

    @SuppressLint("SdCardPath")
    public static boolean isProtectedSystemPath(@Nullable String path) {
        if (path == null) return false;
        String norm = normalizePath(path);
        if ("/".equals(norm)) return true;
        if ("/sdcard".equals(norm) || norm.startsWith("/sdcard/")
                || "/storage".equals(norm) || norm.startsWith("/storage/")
                || "/data/local/tmp".equals(norm) || norm.startsWith("/data/local/tmp/")) {
            return false;
        }
        for (String prefix : PROTECTED_SYSTEM_PREFIXES) {
            if (norm.equals(prefix) || norm.startsWith(prefix + "/")) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    public static String normalizePath(@NonNull String rawPath) {
        String trimmed = rawPath.trim();
        if (trimmed.isEmpty()) return "/";
        String[] parts = trimmed.split("/");
        List<String> stack = new ArrayList<>(parts.length);
        for (String p : parts) {
            if (p.isEmpty() || ".".equals(p)) continue;
            if ("..".equals(p)) {
                if (!stack.isEmpty()) stack.remove(stack.size() - 1);
            } else {
                stack.add(p);
            }
        }
        return stack.isEmpty() ? "/" : "/" + String.join("/", stack);
    }

    public static void confirmFlash(@Nullable Activity activity,
                                    @NonNull List<String> blockTargets,
                                    @Nullable File imageFile,
                                    @NonNull Runnable onProceed) {
        SafetyConfirmation.start(activity, onProceed, null, confirmation -> {
            if (!isEnabled(activity)) confirmation.proceed();
            else showCountdownDialog(activity, assessPartitionFlash(
                    blockTargets, imageFile != null ? imageFile.getAbsolutePath() : null),
                    activity.getString(R.string.partition_guard_flash_proceed), confirmation);
        });
    }

    /**
     * Attaches the 5-second Dead Man safety countdown directly to an existing flash confirmation
     * dialog so the user does not face two stacked modal dialogs.
     */
    public static void attachFlashCountdown(@Nullable Activity activity,
                                            @NonNull AlertDialog dialog,
                                            @NonNull List<String> blockTargets,
                                            @Nullable File imageFile,
                                            @Nullable CheckBox requiredAckCheckbox) {
        if (activity == null || !AppExecutors.isActivityAlive(activity)) {
            dialog.dismiss();
            return;
        }
        Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (pos == null) { dialog.dismiss(); return; }

        if (!isEnabled(activity)) {
            if (requiredAckCheckbox != null) {
                pos.setEnabled(requiredAckCheckbox.isChecked());
                requiredAckCheckbox.setOnCheckedChangeListener((b, checked) -> pos.setEnabled(checked));
            }
            return;
        }

        PartitionRisk risk = assessPartitionFlash(
                blockTargets, imageFile != null ? imageFile.getAbsolutePath() : null);
        if (!risk.requiresCountdown) {
            if (requiredAckCheckbox != null) {
                pos.setEnabled(requiredAckCheckbox.isChecked());
                requiredAckCheckbox.setOnCheckedChangeListener((b, checked) -> pos.setEnabled(checked));
            }
            return;
        }

        CharSequence readyLabel = pos.getText();
        final boolean[] countdownDone = {false};
        pos.setEnabled(false);
        pos.setAlpha(0.55f);

        if (requiredAckCheckbox != null) {
            requiredAckCheckbox.setOnCheckedChangeListener((b, checked) ->
                    pos.setEnabled(countdownDone[0] && checked));
        }

        final CountDownTimer[] timerHolder = new CountDownTimer[1];
        SafetyConfirmation.start(activity, () -> { }, null, confirmation -> {
            confirmation.bindDialog(dialog, () -> {
                if (timerHolder[0] != null) timerHolder[0].cancel();
            });
        });
        CountDownTimer timer = new CountDownTimer(COUNTDOWN_SECONDS * 1000L, 250L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (!AppExecutors.isActivityAlive(activity)) { dialog.dismiss(); return; }
                if (!dialog.isShowing()) return;
                int secs = Math.max(1, (int) Math.ceil(millisUntilFinished / 1000.0));
                pos.setText(activity.getString(R.string.partition_guard_wait, secs));
                pos.setEnabled(false);
                pos.setAlpha(0.55f);
            }

            @Override
            public void onFinish() {
                if (!AppExecutors.isActivityAlive(activity)) { dialog.dismiss(); return; }
                if (!dialog.isShowing()) return;
                countdownDone[0] = true;
                pos.setText(readyLabel);
                pos.setAlpha(1.0f);
                pos.setEnabled(requiredAckCheckbox == null || requiredAckCheckbox.isChecked());
            }
        };
        timerHolder[0] = timer;
        timer.start();
    }

    public static void confirmMount(@Nullable Activity activity,
                                    @Nullable File imageFile,
                                    @NonNull Runnable onProceed) {
        confirmMount(activity, imageFile, onProceed, null);
    }

    public static void confirmMount(@Nullable Activity activity,
                                    @Nullable File imageFile,
                                    @NonNull Runnable onProceed,
                                    @Nullable Runnable onCancelled) {
        SafetyConfirmation.start(activity, onProceed, onCancelled, confirmation -> {
            if (imageFile == null) { confirmation.cancel(); return; }
            // Even ro ext filesystems may replay their journal and write to the source.
            PartitionRisk risk = assessImageMount(imageFile.getAbsolutePath());
            try {
                PartitionRisk canonical = assessImageMount(SafetyPathResolver.resolve(imageFile.getAbsolutePath()));
                if (canonical.requiresCountdown) risk = canonical;
            } catch (Exception failure) {
                risk = new PartitionRisk(true, true, "Cannot resolve the actual mount source.",
                        Collections.singletonList(imageFile.getAbsolutePath()));
            }
            if (!isEnabled(activity) || !risk.requiresCountdown) confirmation.proceed();
            else showCountdownDialog(activity, risk,
                    activity.getString(R.string.partition_guard_mount_proceed), confirmation);
        });
    }

    private static void showCountdownDialog(@NonNull Activity activity,
                                            @NonNull PartitionRisk risk,
                                            @NonNull String proceedLabel,
                                            @NonNull SafetyConfirmation confirmation) {

        var builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        int pad = dp(dialogContext, 18);
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(dialogContext, 10), pad, dp(dialogContext, 6));

        int surfBg = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorSurfaceVariant,
                MaterialColors.getColor(dialogContext, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        int errBg = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorErrorContainer, surfBg);
        int onSurf = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurface, Color.WHITE);
        int errFg = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnErrorContainer, onSurf);
        int onSurfVar = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY);

        if (risk.criticalPartition) {
            TextView banner = new TextView(dialogContext);
            banner.setPadding(dp(dialogContext, 12), dp(dialogContext, 10), dp(dialogContext, 12), dp(dialogContext, 10));
            banner.setTextSize(12.5f);
            banner.setTypeface(Typeface.DEFAULT_BOLD);
            AppFont.applyTo(banner);
            banner.setTextColor(errFg);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(dialogContext, 10));
            bg.setColor(errBg);
            banner.setBackground(bg);
            banner.setText(R.string.partition_guard_critical_banner);
            root.addView(banner);
        }

        TextView msg = new TextView(dialogContext);
        msg.setPadding(0, dp(dialogContext, 10), 0, dp(dialogContext, 8));
        msg.setTextSize(13.5f);
        msg.setTextColor(onSurf);
        AppFont.applyTo(msg);
        msg.setText(risk.summary);
        root.addView(msg);

        if (!risk.targets.isEmpty()) {
            TextView box = new TextView(dialogContext);
            box.setPadding(dp(dialogContext, 10), dp(dialogContext, 8), dp(dialogContext, 10), dp(dialogContext, 8));
            box.setTextSize(12f);
            box.setTypeface(Typeface.MONOSPACE);
            box.setTextColor(onSurfVar);
            GradientDrawable tBg = new GradientDrawable();
            tBg.setCornerRadius(dp(dialogContext, 8));
            tBg.setColor(surfBg);
            box.setBackground(tBg);
            StringBuilder ts = new StringBuilder();
            int limit = Math.min(risk.targets.size(), 5);
            for (int i = 0; i < limit; i++) {
                if (i > 0) ts.append('\n');
                ts.append(risk.targets.get(i));
            }
            box.setText(ts.toString());
            root.addView(box);
        }

        TextView hint = new TextView(dialogContext);
        hint.setPadding(0, dp(dialogContext, 10), 0, 2);
        hint.setTextSize(12f);
        hint.setTextColor(onSurfVar);
        AppFont.applyTo(hint);
        hint.setText(activity.getString(R.string.partition_guard_countdown_hint, COUNTDOWN_SECONDS));
        root.addView(hint);

        // AppCompat replaces custom-view LayoutParams during attachment.
        // Bound measurement instead (55% cap, 48dp minimum viewport,
        // button-panel aware), as in HardeningDialog.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                int minViewport = Math.min(dp(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final CountDownTimer[] timerHolder = new CountDownTimer[1];
        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog dialog = builder
                .setIcon(android.R.drawable.ic_dialog_alert)
                .setTitle(R.string.partition_guard_title)
                .setView(scroll)
                .setCancelable(true)
                .setPositiveButton(activity.getString(R.string.partition_guard_wait, COUNTDOWN_SECONDS),
                        (d, w) -> {
                            if (timerHolder[0] != null) timerHolder[0].cancel();
                            confirmation.proceed();
                        })
                .setNegativeButton(android.R.string.cancel, (d, w) -> {
                    if (timerHolder[0] != null) timerHolder[0].cancel();
                    confirmation.cancel();
                })
                .create();

        dialog.setOnCancelListener(d -> {
            if (timerHolder[0] != null) timerHolder[0].cancel();
            confirmation.cancel();
        });

        confirmation.bindDialog(dialog, () -> {
            if (timerHolder[0] != null) timerHolder[0].cancel();
        });

        dialog.setOnShowListener(dlg -> confirmation.runOnUi(() -> {
            Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pos == null) { dialog.dismiss(); return; }
            pos.setEnabled(false);
            pos.setAlpha(0.55f);
            pos.setTextColor(MaterialColors.getColor(
                    dialogContext, com.google.android.material.R.attr.colorError, onSurf));
            CountDownTimer timer = new CountDownTimer(COUNTDOWN_SECONDS * 1000L, 1000L) {
                @Override
                public void onTick(long millisUntilFinished) {
                    if (!dialog.isShowing()) return;
                    int secs = Math.max(1, (int) Math.ceil(millisUntilFinished / 1000.0));
                    pos.setText(activity.getString(R.string.partition_guard_wait, secs));
                    pos.setEnabled(false);
                    pos.setAlpha(0.55f);
                }

                @Override
                public void onFinish() {
                    if (!dialog.isShowing()) return;
                    pos.setText(proceedLabel);
                    pos.setAlpha(1.0f);
                    pos.setEnabled(true);
                }
            };
            timerHolder[0] = timer;
            timer.start();
            DialogUtil.keepButtonsHorizontal(dialog);
        }));
        dialog.show();
        applyChrome(dialog);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    // The countdown positive button keeps this typeface across its tick
    // label updates (setText does not reset it).
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static int dp(@NonNull Context context, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }
}
