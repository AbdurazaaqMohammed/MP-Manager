/*
 * This file is part of MP Manager.
 *
 * MP Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Dead Man / DFRoot protection model and partition classification adapted from
 * OpenManager (GPL-3.0, uamo11/OpenManager).
 */
package io.github.abdurazaaqmohammed.privilege.api;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Coordinates DFROOT / "Dead Man" system protection for critical partition operations, raw block
 * writes, mount remounts, destructive system modifications, and elevated shell commands.
 */
public final class DeadManProtectionManager {

    public static final String PREF_DEAD_MAN_ENABLED = "dead_man_protection_enabled";
    public static final String PREF_DEAD_MAN_SCRIPT_AUDIT = "dead_man_script_audit_enabled";
    public static final int COUNTDOWN_SECONDS = 5;

    private static volatile EnvironmentState cachedEnv;

    public enum Zone {
        ROOT,
        SYSTEM,
        BOOT_CRITICAL,
        BLOCK_DEVICE,
        USER_STORAGE,
        TEMP_HARMLESS,
        OTHER
    }

    public enum OperationType {
        DELETE,
        WRITE_OR_MODIFY,
        RENAME_OR_MOVE,
        PERMISSIONS_OR_OWNER,
        FLASH_PARTITION,
        MOUNT_SYSTEM,
        REBOOT_CRITICAL,
        SHELL_COMMAND
    }

    public interface PropertyReader {
        @Nullable
        String get(@NonNull String key);
    }

    public interface PathProbe {
        boolean exists(@NonNull String path);
    }

    public static final class EnvironmentState {
        public final boolean rootDetected;
        public final boolean kernelSuDetected;
        public final boolean aPatchDetected;
        public final boolean magiskDetected;
        public final boolean bootloaderLocked;
        @NonNull
        public final String verifiedBootState;
        public final boolean dfrootAtRisk;
        @NonNull
        public final String summary;

        public EnvironmentState(boolean rootDetected,
                                boolean kernelSuDetected,
                                boolean aPatchDetected,
                                boolean magiskDetected,
                                boolean bootloaderLocked,
                                @NonNull String verifiedBootState,
                                boolean dfrootAtRisk,
                                @NonNull String summary) {
            this.rootDetected = rootDetected;
            this.kernelSuDetected = kernelSuDetected;
            this.aPatchDetected = aPatchDetected;
            this.magiskDetected = magiskDetected;
            this.bootloaderLocked = bootloaderLocked;
            this.verifiedBootState = verifiedBootState;
            this.dfrootAtRisk = dfrootAtRisk;
            this.summary = summary;
        }
    }

    public static final class RiskReport {
        public final boolean requiresConfirmation;
        public final boolean dfrootCritical;
        @NonNull
        public final String summary;
        @NonNull
        public final List<String> reasons;
        @NonNull
        public final List<String> targets;
        public final int countdownSeconds;

        public RiskReport(boolean requiresConfirmation,
                          boolean dfrootCritical,
                          @NonNull String summary,
                          @NonNull List<String> reasons,
                          @NonNull List<String> targets,
                          int countdownSeconds) {
            this.requiresConfirmation = requiresConfirmation;
            this.dfrootCritical = dfrootCritical;
            this.summary = summary;
            this.reasons = Collections.unmodifiableList(new ArrayList<>(reasons));
            this.targets = Collections.unmodifiableList(new ArrayList<>(targets));
            this.countdownSeconds = countdownSeconds;
        }

        @NonNull
        public static RiskReport safe() {
            return new RiskReport(false, false, "", Collections.emptyList(), Collections.emptyList(), 0);
        }
    }

    private static final Set<String> PROTECTED_EXACT_DIRS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            "/",
            "/system",
            "/system_ext",
            "/vendor",
            "/product",
            "/odm",
            "/oem",
            "/apex",
            "/boot",
            "/recovery",
            "/init_boot",
            "/vendor_boot",
            "/vendor_dlkm",
            "/system_dlkm",
            "/odm_dlkm",
            "/system_root",
            "/debug_ramdisk",
            "/metadata",
            "/persist",
            "/mnt/vendor",
            "/efs",
            "/data/adb",
            "/data/system",
            "/data/vendor",
            "/data/misc/apexdata",
            "/dev/block"
    )));

    private static final Set<String> BOOT_CRITICAL_ROOT_FILES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            "/init",
            "/init.rc",
            "/default.prop",
            "/prop.default",
            "/sepolicy",
            "/file_contexts",
            "/plat_file_contexts",
            "/vendor_file_contexts",
            "/ueventd.rc",
            "/linkerconfig"
    )));

    private static final Pattern BLOCK_DEVICE_PATTERN = Pattern.compile(
            "^/dev/(block/.*|mmcblk.*|sd[a-z].*|nvme.*|mtd.*|dm-.*|loop.*)$");

    private static final Pattern HARMLESS_DEV_PATTERN = Pattern.compile(
            "^/dev/(null|zero|stdout|stderr|stdin|tty|fd/.*|kmsg)$|^/proc/self/fd/.*$");

    private static final Pattern KERNEL_TUNABLE_PATTERN = Pattern.compile(
            "^(/proc|/sys)(/.*)?$");

    private static final Pattern BOOT_IMAGE_NAME_PATTERN = Pattern.compile(
            "^(boot|init_boot|vendor_boot|recovery|vbmeta|vbmeta_system|vbmeta_vendor|dtbo|super|abl|xbl|xbl_config|tz|hyp|rpm|modem|dsp|uefisecapp)(_[ab])?\\.(img|elf|mbn|bin)$",
            Pattern.CASE_INSENSITIVE);

    private static final Set<String> PRIMARY_USER_FOLDERS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            "alarms", "android", "audiobooks", "dcim", "documents", "download",
            "movies", "music", "notifications", "pictures", "podcasts", "recordings", "ringtones"
    )));

    private DeadManProtectionManager() {
    }

    public static boolean isEnabled(@Nullable Context context) {
        if (context == null) return true;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return prefs.getBoolean(PREF_DEAD_MAN_ENABLED, true);
    }

    public static void setEnabled(@NonNull Context context, boolean enabled) {
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putBoolean(PREF_DEAD_MAN_ENABLED, enabled)
                .apply();
    }

    public static boolean isScriptAuditEnabled(@Nullable Context context) {
        if (context == null) return true;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return prefs.getBoolean(PREF_DEAD_MAN_SCRIPT_AUDIT, true);
    }

    public static void setScriptAuditEnabled(@NonNull Context context, boolean enabled) {
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putBoolean(PREF_DEAD_MAN_SCRIPT_AUDIT, enabled)
                .apply();
    }

    @NonNull
    public static String normalizePath(@Nullable String cwd, @Nullable String rawPath) {
        if (rawPath == null) return "/";
        String trimmed = rawPath.trim();
        if (trimmed.isEmpty()) return "/";

        String combined;
        if (trimmed.startsWith("/")) {
            combined = trimmed;
        } else {
            String base = (cwd == null || cwd.trim().isEmpty()) ? "/" : cwd.trim();
            combined = base.endsWith("/") ? base + trimmed : base + "/" + trimmed;
        }

        String[] parts = combined.split("/");
        List<String> stack = new ArrayList<>(parts.length);
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) {
                if (!stack.isEmpty()) stack.remove(stack.size() - 1);
            } else {
                stack.add(part);
            }
        }
        return stack.isEmpty() ? "/" : "/" + String.join("/", stack);
    }

    @NonNull
    public static Zone classifyZone(@Nullable String rawPath) {
        return classifyZone(rawPath, SafetyPathResolver::resolve);
    }

    @NonNull
    static Zone classifyZone(@Nullable String rawPath, @NonNull SafetyPathResolver.Resolver pathResolver) {
        if (rawPath == null || rawPath.trim().isEmpty()) return Zone.OTHER;
        Zone lexical = classifyLexicalZone(rawPath);
        try {
            String resolved = pathResolver.resolve(absoluteOperand(rawPath));
            Zone canonical = classifyLexicalZone(resolved);
            return zoneRisk(lexical) >= zoneRisk(canonical) ? lexical : canonical;
        } catch (Exception failure) {
            return zoneRisk(lexical) > 0 ? lexical : Zone.SYSTEM;
        }
    }

    private static String absoluteOperand(String rawPath) {
        // Keep '..' until the filesystem resolver has followed any preceding symlinks.
        return rawPath.startsWith("/") ? rawPath : "/" + rawPath;
    }

    private static int zoneRisk(Zone zone) {
        return switch (zone) {
            case BLOCK_DEVICE, BOOT_CRITICAL -> 3;
            case ROOT, SYSTEM -> 2;
            default -> 0;
        };
    }

    @NonNull
    private static Zone classifyLexicalZone(@Nullable String rawPath) {
        if (rawPath == null || rawPath.trim().isEmpty()) return Zone.OTHER;
        String path = normalizePath("/", rawPath);

        if (HARMLESS_DEV_PATTERN.matcher(path).matches()) {
            return Zone.TEMP_HARMLESS;
        }
        if ("/data/local/tmp".equals(path) || path.startsWith("/data/local/tmp/")) {
            return Zone.USER_STORAGE;
        }
        if (BLOCK_DEVICE_PATTERN.matcher(path).matches()) {
            return Zone.BLOCK_DEVICE;
        }
        if (isUserStoragePath(path)) {
            if (hasTraversalIntoProtectedTail(rawPath)) {
                return Zone.SYSTEM;
            }
            return Zone.USER_STORAGE;
        }
        if ("/".equals(path)) {
            return Zone.ROOT;
        }
        if (BOOT_CRITICAL_ROOT_FILES.contains(path) || path.startsWith("/fstab.")) {
            return Zone.BOOT_CRITICAL;
        }
        String fileName = path.substring(path.lastIndexOf('/') + 1);
        if (BOOT_IMAGE_NAME_PATTERN.matcher(fileName).matches()) {
            return Zone.BOOT_CRITICAL;
        }
        for (String protectedRoot : PROTECTED_EXACT_DIRS) {
            if ("/".equals(protectedRoot)) continue;
            if (path.equals(protectedRoot) || path.startsWith(protectedRoot + "/")) {
                if (protectedRoot.contains("boot") || "/recovery".equals(protectedRoot)) {
                    return Zone.BOOT_CRITICAL;
                }
                return Zone.SYSTEM;
            }
        }
        // Top-level directory right under "/" other than safe paths (/storage, /sdcard, /data/local/tmp)
        int secondSlash = path.indexOf('/', 1);
        if (secondSlash < 0 && !"/sdcard".equals(path) && !"/storage".equals(path) && !"/tmp".equals(path)) {
            return Zone.ROOT;
        }
        return Zone.OTHER;
    }

    public static boolean isProtectedPath(@Nullable String path) {
        Zone zone = classifyZone(path);
        return zone == Zone.ROOT
                || zone == Zone.SYSTEM
                || zone == Zone.BOOT_CRITICAL
                || zone == Zone.BLOCK_DEVICE;
    }

    public static boolean isCriticalBlockOrBoot(@Nullable String path) {
        Zone zone = classifyZone(path);
        if (zone == Zone.BLOCK_DEVICE || zone == Zone.BOOT_CRITICAL) return true;
        if (zone == Zone.USER_STORAGE || zone == Zone.TEMP_HARMLESS) return false;
        return path != null && isCriticalBootImage(path);
    }

    public static boolean isCriticalBootImage(@Nullable String path) {
        if (path == null) return false;
        String normalized = normalizePath("/", path);
        if (isUserStoragePath(normalized)
                || "/data/local/tmp".equals(normalized)
                || normalized.startsWith("/data/local/tmp/")) {
            return false;
        }
        String name = normalized.substring(normalized.lastIndexOf('/') + 1);
        return BOOT_IMAGE_NAME_PATTERN.matcher(name).matches();
    }

    public static boolean isKernelTunablePath(@Nullable String path) {
        if (path == null) return false;
        return KERNEL_TUNABLE_PATTERN.matcher(normalizePath("/", path)).matches();
    }

    public static boolean isUserStoragePath(@Nullable String rawPath) {
        if (rawPath == null) return false;
        String path = normalizePath("/", rawPath);
        return "/sdcard".equals(path)
                || path.startsWith("/sdcard/")
                || "/storage".equals(path)
                || path.startsWith("/storage/")
                || "/mnt/sdcard".equals(path)
                || path.startsWith("/mnt/sdcard/");
    }

    public static boolean isMainUserStorageRootOrPrimary(@Nullable String rawPath) {
        if (rawPath == null) return false;
        String path = normalizePath("/", rawPath);
        if ("/sdcard".equals(path) || "/storage".equals(path)
                || "/storage/emulated".equals(path)
                || "/storage/emulated/0".equals(path)
                || "/storage/self".equals(path)
                || "/storage/self/primary".equals(path)) {
            return true;
        }
        if (path.startsWith("/storage/emulated/")) {
            String rest = path.substring("/storage/emulated/".length());
            String[] segs = rest.split("/");
            if (segs.length <= 1) return true;
            if (segs.length == 2 && PRIMARY_USER_FOLDERS.contains(segs[1].toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        if (path.startsWith("/sdcard/")) {
            String rest = path.substring("/sdcard/".length());
            String[] segs = rest.split("/");
            return segs.length == 1 && PRIMARY_USER_FOLDERS.contains(segs[0].toLowerCase(Locale.ROOT));
        }
        if (path.startsWith("/storage/")) {
            String rest = path.substring("/storage/".length());
            return !rest.contains("/");
        }
        return false;
    }

    @NonNull
    public static RiskReport assessFileOperation(@NonNull OperationType op,
                                                 @Nullable String singleTarget,
                                                 boolean elevatedAccess) {
        if (singleTarget == null || singleTarget.trim().isEmpty()) {
            return RiskReport.safe();
        }
        return assessFileOperation(op, Collections.singletonList(singleTarget), elevatedAccess);
    }

    @NonNull
    public static RiskReport assessFileOperation(@NonNull OperationType op,
                                                  @NonNull List<String> targets,
                                                  boolean elevatedAccess) {
        return assessFileOperation(op, targets, elevatedAccess, SafetyPathResolver::resolve);
    }

    @NonNull
    public static RiskReport assessFileOperation(@NonNull OperationType op,
                                                  @NonNull List<String> targets,
                                                  boolean elevatedAccess,
                                                  @NonNull SafetyPathResolver.Resolver pathResolver) {
        if (targets.isEmpty() && op != OperationType.REBOOT_CRITICAL) {
            return RiskReport.safe();
        }
        Set<String> reasons = new LinkedHashSet<>();
        Set<String> flagged = new LinkedHashSet<>();
        boolean dfrootCritical = false;

        if (op == OperationType.REBOOT_CRITICAL) {
            reasons.add("System power/reboot transition can lock in modified partition or DFRoot state.");
            dfrootCritical = true;
        } else if (op == OperationType.FLASH_PARTITION) {
            reasons.add("Writing directly to a raw block partition can permanently brick the device.");
            dfrootCritical = true;
            flagged.addAll(targets);
        }

        for (String target : targets) {
            if (target == null || target.trim().isEmpty()) continue;
            String normalized = normalizePath("/", target);
            Zone lexical = classifyLexicalZone(target);
            try {
                String resolved = pathResolver.resolve(absoluteOperand(target));
                if (resolved == null) throw new java.io.IOException("Path resolution unavailable");
                String canonical = normalizePath("/", resolved);
                if (zoneRisk(classifyLexicalZone(canonical)) > zoneRisk(lexical)) normalized = canonical;
            } catch (Exception failure) {
                flagged.add(normalized);
                reasons.add("Cannot resolve the actual operation target (" + normalized + ").");
                if (zoneRisk(lexical) == 0) continue;
            }
            Zone zone = classifyLexicalZone(normalized);
            if (zoneRisk(lexical) > zoneRisk(zone)) zone = lexical;

            if (zone == Zone.BLOCK_DEVICE) {
                flagged.add(normalized);
                reasons.add("Targets a raw block device (" + normalized + ").");
                dfrootCritical = true;
            } else if (zone == Zone.BOOT_CRITICAL || isCriticalBootImage(normalized)) {
                flagged.add(normalized);
                reasons.add("Targets a boot/firmware/critical root image (" + normalized + ").");
                dfrootCritical = true;
            } else if (zone == Zone.ROOT || zone == Zone.SYSTEM) {
                flagged.add(normalized);
                reasons.add("Targets a protected system partition or OS directory (" + normalized + ").");
                dfrootCritical = true;
            } else if (op == OperationType.DELETE && isMainUserStorageRootOrPrimary(normalized)) {
                flagged.add(normalized);
                reasons.add("Bulk deletion of main user storage folder (" + normalized + ").");
            } else if (elevatedAccess && isKernelTunablePath(normalized)) {
                flagged.add(normalized);
                reasons.add("Modifies kernel/proc sysfs interface (" + normalized + ").");
            }
        }

        if (reasons.isEmpty()) {
            return RiskReport.safe();
        }

        String summary = buildSummaryText(op, dfrootCritical, reasons);
        return new RiskReport(true, dfrootCritical, summary,
                new ArrayList<>(reasons), new ArrayList<>(flagged), COUNTDOWN_SECONDS);
    }

    @NonNull
    public static EnvironmentState inspectEnvironmentCached() {
        EnvironmentState env = cachedEnv;
        if (env == null) {
            env = inspectEnvironment();
            cachedEnv = env;
        }
        return env;
    }

    @NonNull
    public static EnvironmentState inspectEnvironment() {
        return inspectEnvironment(DeadManProtectionManager::readSystemProperty,
                path -> new File(path).exists());
    }

    @NonNull
    public static EnvironmentState inspectEnvironment(@NonNull PropertyReader props,
                                                      @NonNull PathProbe probe) {
        String vbState = safeLower(props.get("ro.boot.verifiedbootstate"));
        String flashLocked = safeLower(props.get("ro.boot.flash.locked"));
        String vbmetaState = safeLower(props.get("ro.boot.vbmeta.device_state"));

        boolean bootloaderLocked = "1".equals(flashLocked)
                || "locked".equals(vbmetaState)
                || "green".equals(vbState)
                || "yellow".equals(vbState);

        boolean ksu = probe.exists("/data/adb/ksu") || probe.exists("/data/adb/ksud");
        boolean apatch = probe.exists("/data/adb/ap") || probe.exists("/data/adb/apd");
        boolean magisk = probe.exists("/data/adb/magisk");
        boolean suBinary = probe.exists("/system/bin/su")
                || probe.exists("/system/xbin/su")
                || probe.exists("/sbin/su")
                || probe.exists("/vendor/bin/su")
                || probe.exists("/su/bin/su");

        boolean rootDetected = ksu || apatch || magisk || suBinary;
        boolean dfrootAtRisk = rootDetected && bootloaderLocked;

        StringBuilder sb = new StringBuilder();
        if (dfrootAtRisk) {
            sb.append("DFRoot warning: root tooling active with locked/verified bootloader state");
        } else if (rootDetected) {
            sb.append("Root environment active; system partition modifications guarded");
        } else {
            sb.append("Standard user mode; Dead Man rules active for shell and partition operations");
        }
        if (!vbState.isEmpty()) {
            sb.append(" (verifiedbootstate=").append(vbState).append(')');
        }

        return new EnvironmentState(
                rootDetected,
                ksu,
                apatch,
                magisk,
                bootloaderLocked,
                vbState,
                dfrootAtRisk,
                sb.toString());
    }

    @NonNull
    public static List<String> getProtectedRulesSummary() {
        return Arrays.asList(
                "Root & OS Partitions: /, /system, /system_ext, /vendor, /product, /odm, /oem, /apex, /vendor_dlkm, /system_dlkm, /odm_dlkm",
                "Boot & Metadata: /boot, /recovery, /init_boot, /vendor_boot, /init, /default.prop, /sepolicy, /fstab.*, /data/adb, /data/system, /persist, /metadata, /efs",
                "Firmware & Boot Images: boot*.img, init_boot*.img, vendor_boot*.img, recovery*.img, vbmeta*.img, dtbo*.img, super*.img, abl*/xbl*/tz* images",
                "Raw Block Devices: /dev/block/*, /dev/mmcblk*, /dev/sd*, /dev/nvme*, /dev/mtd*, /dev/dm-*, /dev/loop*",
                "Blocked/Guarded Commands: mount -o remount,rw / system mounts; dd of=/dev/block/...; mkfs*/mke2fs/wipefs/blkdiscard/fdisk/parted; rm/mv/chmod/chown/redirections targeting protected partitions; reboot/poweroff/chroot"
        );
    }

    private static boolean hasTraversalIntoProtectedTail(@NonNull String rawPath) {
        if (!rawPath.contains("..")) return false;
        String[] segments = rawPath.split("/");
        int lastDotDot = -1;
        for (int i = 0; i < segments.length; i++) {
            if ("..".equals(segments[i])) lastDotDot = i;
        }
        if (lastDotDot < 0) return false;
        StringBuilder tail = new StringBuilder();
        for (int i = lastDotDot + 1; i < segments.length; i++) {
            if (!segments[i].isEmpty()) {
                tail.append('/').append(segments[i]);
            }
        }
        if (tail.length() == 0) return true;
        String t = tail.toString();
        return t.equals("/system") || t.startsWith("/system/")
                || t.equals("/vendor") || t.startsWith("/vendor/")
                || t.equals("/dev/block") || t.startsWith("/dev/block/");
    }

    @NonNull
    private static String buildSummaryText(@NonNull OperationType op,
                                           boolean dfrootCritical,
                                           @NonNull Iterable<String> reasons) {
        StringBuilder sb = new StringBuilder();
        if (dfrootCritical) {
            sb.append("CRITICAL SYSTEM PROTECTION (DFRoot / Dead Man)\n");
        } else {
            sb.append("DEAD MAN SAFETY WARNING\n");
        }
        sb.append("Action: ").append(describeOp(op)).append('\n');
        int count = 0;
        for (String r : reasons) {
            if (count >= 4) {
                sb.append("• Additional risk rules triggered...\n");
                break;
            }
            sb.append("• ").append(r).append('\n');
            count++;
        }
        return sb.toString().trim();
    }

    @NonNull
    private static String describeOp(@NonNull OperationType op) {
        return switch (op) {
            case DELETE -> "Delete / wipe critical path";
            case WRITE_OR_MODIFY -> "Write / overwrite protected file";
            case RENAME_OR_MOVE -> "Move / rename protected path";
            case PERMISSIONS_OR_OWNER -> "Change permissions / ownership on protected path";
            case FLASH_PARTITION -> "Flash image to raw block partition";
            case MOUNT_SYSTEM -> "Mount / remount system or image";
            case REBOOT_CRITICAL -> "Device reboot / power state change";
            case SHELL_COMMAND -> "Execute high-risk shell command or script";
        };
    }

    @Nullable
    private static String readSystemProperty(@NonNull String key) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Method get = sp.getMethod("get", String.class, String.class);
            Object val = get.invoke(null, key, "");
            return val != null ? val.toString() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    @NonNull
    private static String safeLower(@Nullable String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
