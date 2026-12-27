package io.github.abdurazaaqmohammed.re.impl.apktools.extract;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;

import java.io.File;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Permission risk counter for pre-install scans, kept inside the reverse
 * engineering module so bridges stay free of feature.apk edges. Classification
 * mirrors the extractor permission risk table and system protectionLevel
 * fallback.
 */
final class InstallPermissionRisk {

    private static final Set<String> HIGH = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.READ_CONTACTS",
            "android.permission.WRITE_CONTACTS",
            "android.permission.GET_ACCOUNTS",
            "android.permission.READ_CALL_LOG",
            "android.permission.WRITE_CALL_LOG",
            "android.permission.PROCESS_OUTGOING_CALLS",
            "android.permission.CALL_PHONE",
            "android.permission.ANSWER_PHONE_CALLS",
            "android.permission.ADD_VOICEMAIL",
            "android.permission.USE_SIP",
            "android.permission.READ_PHONE_STATE",
            "android.permission.READ_PHONE_NUMBERS",
            "android.permission.MODIFY_PHONE_STATE",
            "android.permission.READ_SMS",
            "android.permission.SEND_SMS",
            "android.permission.RECEIVE_SMS",
            "android.permission.RECEIVE_MMS",
            "android.permission.RECEIVE_WAP_PUSH",
            "android.permission.READ_CALENDAR",
            "android.permission.WRITE_CALENDAR",
            "android.permission.BODY_SENSORS",
            "android.permission.BODY_SENSORS_BACKGROUND",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_MEDIA_AUDIO",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.INSTALL_PACKAGES",
            "android.permission.REQUEST_DELETE_PACKAGES",
            "android.permission.DELETE_PACKAGES",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.SYSTEM_OVERLAY_WINDOW",
            "android.permission.WRITE_SETTINGS",
            "android.permission.WRITE_SECURE_SETTINGS",
            "android.permission.PACKAGE_USAGE_STATS",
            "android.permission.CAPTURE_VIDEO_OUTPUT",
            "android.permission.PROJECT_MEDIA",
            "android.permission.QUERY_ALL_PACKAGES",
            "com.android.permission.GET_INSTALLED_APPS",
            "android.permission.BIND_ACCESSIBILITY_SERVICE",
            "android.permission.BIND_DEVICE_ADMIN",
            "android.permission.BIND_VPN_SERVICE",
            "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE",
            "android.permission.READ_LOGS",
            "android.permission.FOREGROUND_SERVICE_CAMERA",
            "android.permission.FOREGROUND_SERVICE_MICROPHONE",
            "android.permission.FOREGROUND_SERVICE_LOCATION",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION",
            "android.permission.ACCESS_SUPERUSER",
            "com.noshufou.android.su.permission.SUPERUSER"
    )));

    private static final Set<String> MEDIUM = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.BLUETOOTH",
            "android.permission.BLUETOOTH_ADMIN",
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.BLUETOOTH_SCAN",
            "android.permission.BLUETOOTH_ADVERTISE",
            "android.permission.NEARBY_WIFI_DEVICES",
            "android.permission.ACTIVITY_RECOGNITION",
            "com.google.android.gms.permission.ACTIVITY_RECOGNITION",
            "android.permission.MODIFY_AUDIO_SETTINGS",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            "android.permission.FOREGROUND_SERVICE_SHORT_SERVICE",
            "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            "android.permission.KILL_BACKGROUND_PROCESSES",
            "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
            "android.permission.SCHEDULE_EXACT_ALARM",
            "android.permission.USE_EXACT_ALARM",
            "android.permission.USE_FULL_SCREEN_INTENT",
            "android.permission.CHANGE_WIFI_STATE",
            "android.permission.CHANGE_NETWORK_STATE",
            "android.permission.NFC",
            "android.permission.USE_BIOMETRIC",
            "android.permission.USE_FINGERPRINT",
            "android.permission.ACCESS_NOTIFICATION_POLICY",
            "com.google.android.gms.permission.AD_ID",
            "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
            "android.permission.ACCESS_ADSERVICES_AD_ID",
            "android.permission.ACCESS_ADSERVICES_TOPICS",
            "android.permission.ACCESS_ADSERVICES_CUSTOM_AUDIENCE",
            "com.android.vending.BILLING",
            "com.android.vending.CHECK_LICENSE",
            "android.hardware.usb.host",
            "android.hardware.usb.accessory"
    )));

    private static final Set<String> NORMAL = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.WAKE_LOCK",
            "android.permission.VIBRATE",
            "android.permission.FLASHLIGHT",
            "android.permission.EXPAND_STATUS_BAR",
            "com.android.launcher.permission.INSTALL_SHORTCUT",
            "com.android.launcher.permission.UNINSTALL_SHORTCUT",
            "com.google.android.c2dm.permission.RECEIVE",
            "com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE",
            "android.permission.HIGH_SAMPLING_RATE_SENSORS",
            "android.permission.SET_WALLPAPER",
            "android.permission.SET_WALLPAPER_HINTS",
            "android.permission.REORDER_TASKS"
    )));

    private InstallPermissionRisk() {
    }

    /** Returns {high, medium, normal} counts over deduplicated requested permissions. */
    static int[] countRisk(Context context, List<File> apks, File baseApk, PackageInfo baseInfo,
                           Map<String, PackageInfo> fetchedByPath) {
        int[] counts = new int[]{0, 0, 0};
        try {
            PackageManager pm = context.getPackageManager();
            Set<String> unique = new LinkedHashSet<>();
            if (apks != null) {
                for (File apk : apks) {
                    if (apk == null) continue;
                    String path = apk.getAbsolutePath();
                    PackageInfo pi = fetchedByPath != null ? fetchedByPath.get(path) : null;
                    if (pi == null && baseInfo != null && baseApk != null
                            && path.equals(baseApk.getAbsolutePath())) {
                        pi = baseInfo;
                    }
                    if (pi == null) {
                        try {
                            pi = pm.getPackageArchiveInfo(path, PackageManager.GET_PERMISSIONS);
                        } catch (Throwable ignored) {
                        }
                    }
                    if (pi == null) continue;
                    if (fetchedByPath != null) fetchedByPath.put(path, pi);
                    collectPermissions(pi.requestedPermissions, unique);
                }
            }
            for (String perm : unique) {
                int risk = classify(pm, perm);
                if (risk == 0) counts[0]++;
                else if (risk == 1) counts[1]++;
                else counts[2]++;
            }
        } catch (Throwable ignored) {
            return new int[]{0, 0, 0};
        }
        return counts;
    }

    private static void collectPermissions(String[] permissions, Collection<String> out) {
        if (permissions == null) return;
        for (String p : permissions) {
            if (p != null) {
                String trimmed = p.trim();
                if (!trimmed.isEmpty()) out.add(trimmed);
            }
        }
    }

    /** Returns 0 = HIGH, 1 = MEDIUM, 2 = NORMAL. */
    private static int classify(PackageManager pm, String perm) {
        if (HIGH.contains(perm)) return 0;
        if (MEDIUM.contains(perm)) return 1;
        if (NORMAL.contains(perm)) return 2;
        if (perm.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
                || perm.endsWith(".C2D_MESSAGE")
                || perm.contains(".BADGE_")) {
            return 2;
        }
        if (perm.startsWith("android.permission.FOREGROUND_SERVICE_")) return 1;

        PermissionInfo sysInfo = null;
        try {
            sysInfo = pm.getPermissionInfo(perm, 0);
        } catch (Exception ignored) {
        }
        if (sysInfo != null) {
            int base = sysInfo.protectionLevel & PermissionInfo.PROTECTION_MASK_BASE;
            if (base == PermissionInfo.PROTECTION_DANGEROUS) return 0;
            if (base == PermissionInfo.PROTECTION_SIGNATURE
                    || base == PermissionInfo.PROTECTION_SIGNATURE_OR_SYSTEM
                    || (sysInfo.protectionLevel & PermissionInfo.PROTECTION_FLAG_PRIVILEGED) != 0
                    || (sysInfo.protectionLevel & PermissionInfo.PROTECTION_FLAG_APPOP) != 0) {
                return 1;
            }
            return 2;
        }
        String upper = perm.toUpperCase(Locale.ROOT);
        if (upper.contains("SUPERUSER")
                || upper.contains(".ROOT")
                || upper.contains("INSTALL_PACKAGE")
                || upper.contains("DELETE_PACKAGE")
                || upper.contains("OVERLAY")
                || upper.contains("GET_INSTALLED_APPS")
                || upper.contains("READ_SMS")
                || upper.contains("CALL_LOG")
                || upper.contains("ACCESSIBILITY")) {
            return 0;
        }
        return 2;
    }
}
