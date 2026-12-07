package io.github.abdurazaaqmohammed.ui.editor;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.os.CountDownTimer;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

/**
 * Safety guard for elevated root write-backs from text and hex editors.
 * Classifies critical system partitions, raw block devices, boot/firmware images,
 * and traversal paths, enforcing a mandatory 5-second Dead Man countdown when
 * {@code dead_man_protection_enabled} is active.
 */
public final class SystemWriteGuard {

    public static final String PREF_DEAD_MAN_PROTECTION = "dead_man_protection_enabled";
    public static final long COUNTDOWN_MILLIS = 5000L;
    public static final long COUNTDOWN_INTERVAL_MILLIS = 1000L;

    public enum RiskReason {
        SAFE,
        SYSTEM_ROOT,
        CRITICAL_PARTITION,
        RAW_BLOCK_DEVICE,
        BOOT_FIRMWARE_IMAGE,
        PATH_TRAVERSAL
    }

    private static final String[] CRITICAL_PREFIXES = {
            "/system",
            "/system_ext",
            "/vendor",
            "/product",
            "/odm",
            "/oem",
            "/apex",
            "/boot",
            "/recovery",
            "/data/adb",
            "/data/system"
    };

    private static final String[] CRITICAL_FILES = {
            "/init",
            "/default.prop"
    };

    private static final String[] BLOCK_PREFIXES = {
            "/dev/block",
            "/dev/mmcblk",
            "/dev/mtd",
            "/dev/nvme"
    };

    private static final String[] IMAGE_PREFIXES = {
            "boot",
            "init_boot",
            "vendor_boot",
            "vbmeta",
            "dtbo",
            "recovery",
            "super"
    };

    private SystemWriteGuard() {
    }

    @NonNull
    public static String normalizePath(@Nullable String rawPath) {
        if (rawPath == null) {
            return "";
        }
        String trimmed = rawPath.trim().replace('\\', '/');
        if (trimmed.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(trimmed.length());
        boolean prevSlash = false;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '/') {
                if (!prevSlash) {
                    sb.append(c);
                }
                prevSlash = true;
            } else {
                sb.append(c);
                prevSlash = false;
            }
        }
        if (sb.length() > 1 && sb.charAt(sb.length() - 1) == '/') {
            sb.setLength(sb.length() - 1);
        }
        return sb.toString();
    }

    @NonNull
    @SuppressLint("SdCardPath")
    public static RiskReason classifyPath(@Nullable String rawPath) {
        String path = normalizePath(rawPath);
        if (path.isEmpty()) {
            return RiskReason.SAFE;
        }
        if (path.equals("..") || path.contains("../") || path.endsWith("/..")) {
            return RiskReason.PATH_TRAVERSAL;
        }
        if (path.equals("/")) {
            return RiskReason.SYSTEM_ROOT;
        }
        String lower = path.toLowerCase(Locale.ROOT);
        for (String prefix : BLOCK_PREFIXES) {
            if (lower.equals(prefix) || lower.startsWith(prefix + "/")) {
                return RiskReason.RAW_BLOCK_DEVICE;
            }
        }
        for (String prefix : CRITICAL_PREFIXES) {
            if (lower.equals(prefix) || lower.startsWith(prefix + "/")) {
                return RiskReason.CRITICAL_PARTITION;
            }
        }
        for (String exact : CRITICAL_FILES) {
            if (lower.equals(exact)) {
                return RiskReason.CRITICAL_PARTITION;
            }
        }
        String baseName = baseName(lower);
        if (baseName.startsWith("fstab.")) {
            return RiskReason.CRITICAL_PARTITION;
        }
        if (baseName.endsWith(".img")) {
            for (String imgPrefix : IMAGE_PREFIXES) {
                if (baseName.startsWith(imgPrefix)) {
                    return RiskReason.BOOT_FIRMWARE_IMAGE;
                }
            }
        }
        // User storage roots themselves are never flagged as system partitions
        if (lower.startsWith("/sdcard/") || lower.startsWith("/storage/emulated/")) {
            return RiskReason.SAFE;
        }
        return RiskReason.SAFE;
    }

    public static boolean isProtectedSystemPath(@Nullable String rawPath) {
        return classifyPath(rawPath) != RiskReason.SAFE;
    }

    public static boolean isDeadManProtectionEnabled(@NonNull Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_DEAD_MAN_PROTECTION, true);
    }

    private static String baseName(@NonNull String normalizedLowerPath) {
        int idx = normalizedLowerPath.lastIndexOf('/');
        return idx >= 0 ? normalizedLowerPath.substring(idx + 1) : normalizedLowerPath;
    }

    public static void guardSystemWrite(@NonNull Activity activity,
                                        @Nullable String targetPath,
                                        @NonNull Runnable onConfirmed) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        RiskReason reason = classifyPath(targetPath);
        boolean criticalPath = reason != RiskReason.SAFE;
        boolean needsWriteConfirm = criticalPath || PrivilegeManager.Staging.needsWriteConfirm(targetPath);
        if (!needsWriteConfirm) {
            onConfirmed.run();
            return;
        }

        if (!isDeadManProtectionEnabled(activity)) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(activity.getString(R.string.editor_write_system))
                    .setMessage(activity.getString(R.string.editor_write_system_msg, targetPath))
                    .setPositiveButton(android.R.string.ok, (d, w) -> onConfirmed.run())
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }

        String displayPath = targetPath == null ? "" : targetPath;
        String message = activity.getString(
                R.string.editor_deadman_write_msg,
                displayPath,
                reasonLabel(activity, reason)
        );

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(activity.getString(R.string.editor_deadman_write_title))
                .setMessage(message)
                .setPositiveButton(
                        activity.getString(R.string.editor_deadman_confirm_countdown, 5),
                        (d, w) -> onConfirmed.run()
                )
                .setNegativeButton(android.R.string.cancel, null)
                .create();

        final CountDownTimer[] timerHolder = new CountDownTimer[1];
        dialog.setOnShowListener(d -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (positive == null) {
                return;
            }
            positive.setEnabled(false);
            timerHolder[0] = new CountDownTimer(COUNTDOWN_MILLIS, COUNTDOWN_INTERVAL_MILLIS) {
                @Override
                public void onTick(long millisUntilFinished) {
                    int seconds = (int) Math.ceil(millisUntilFinished / 1000.0);
                    if (seconds < 1) {
                        seconds = 1;
                    }
                    positive.setText(activity.getString(R.string.editor_deadman_confirm_countdown, seconds));
                }

                @Override
                public void onFinish() {
                    positive.setText(activity.getString(R.string.editor_deadman_confirm_ready));
                    positive.setEnabled(true);
                }
            }.start();
        });
        dialog.setOnDismissListener(d -> {
            if (timerHolder[0] != null) {
                timerHolder[0].cancel();
                timerHolder[0] = null;
            }
        });
        dialog.show();
    }

    @NonNull
    private static String reasonLabel(@NonNull Context context, @NonNull RiskReason reason) {
        switch (reason) {
            case SYSTEM_ROOT:
                return context.getString(R.string.editor_deadman_reason_root);
            case RAW_BLOCK_DEVICE:
                return context.getString(R.string.editor_deadman_reason_block);
            case BOOT_FIRMWARE_IMAGE:
                return context.getString(R.string.editor_deadman_reason_image);
            case PATH_TRAVERSAL:
                return context.getString(R.string.editor_deadman_reason_traversal);
            case CRITICAL_PARTITION:
            default:
                return context.getString(R.string.editor_deadman_reason_partition);
        }
    }
}
