package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.apk.PermissionCategoryRules;
import io.github.abdurazaaqmohammed.domain.apk.PermissionRiskRules;

/**
 * Classifies APK requested permissions by risk level (High, Medium, Normal) and
 * resolves human-readable titles, purpose explanations, and protection summaries.
 */
public final class ApkPermissionAnalyzer {

    public enum Risk {
        HIGH(R.string.perm_risk_high),
        MEDIUM(R.string.perm_risk_medium),
        NORMAL(R.string.perm_risk_normal);

        @StringRes
        private final int labelRes;

        Risk(@StringRes int labelRes) {
            this.labelRes = labelRes;
        }

        @NonNull
        public String getLabel(@NonNull Context context) {
            return context.getString(labelRes);
        }
    }

    public static final class Entry {
        public final String fullName;
        public final String shortName;
        public final String title;
        public final String description;
        public final String protectionSummary;
        public final Risk risk;
        public final boolean declaredByApk;

        public Entry(@NonNull String fullName,
                     @NonNull String shortName,
                     @NonNull String title,
                     @NonNull String description,
                     @NonNull String protectionSummary,
                     @NonNull Risk risk,
                     boolean declaredByApk) {
            this.fullName = fullName;
            this.shortName = shortName;
            this.title = title;
            this.description = description;
            this.protectionSummary = protectionSummary;
            this.risk = risk;
            this.declaredByApk = declaredByApk;
        }

        public boolean matchesQuery(@NonNull String lowerQuery) {
            if (lowerQuery.isEmpty()) return true;
            return fullName.toLowerCase(Locale.ROOT).contains(lowerQuery)
                    || shortName.toLowerCase(Locale.ROOT).contains(lowerQuery)
                    || title.toLowerCase(Locale.ROOT).contains(lowerQuery)
                    || description.toLowerCase(Locale.ROOT).contains(lowerQuery);
        }
    }

    private static final Set<String> HIGH_RISK_PERMISSIONS = new HashSet<>(Arrays.asList(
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
    ));

    private static final Set<String> MEDIUM_RISK_PERMISSIONS = new HashSet<>(Arrays.asList(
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
    ));

    private static final Set<String> NORMAL_RISK_PERMISSIONS = new HashSet<>(Arrays.asList(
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
    ));

    private static final Set<String> ACRONYMS = new HashSet<>(Arrays.asList(
            "SMS", "MMS", "NFC", "VPN", "GPS", "USB", "ID", "SIP", "IR",
            "BLE", "UID", "IMEI", "MAC", "AI", "UI", "SIM", "AD", "LTE",
            "DRM", "DNS", "APK", "WAP"
    ));

    private static final Map<String, Integer> CURATED_DESCRIPTIONS = new HashMap<>();

    static {
        CURATED_DESCRIPTIONS.put("android.permission.CAMERA", R.string.perm_desc_camera);
        CURATED_DESCRIPTIONS.put("android.permission.RECORD_AUDIO", R.string.perm_desc_record_audio);
        CURATED_DESCRIPTIONS.put("android.permission.ACCESS_FINE_LOCATION", R.string.perm_desc_fine_location);
        CURATED_DESCRIPTIONS.put("android.permission.ACCESS_COARSE_LOCATION", R.string.perm_desc_coarse_location);
        CURATED_DESCRIPTIONS.put("android.permission.ACCESS_BACKGROUND_LOCATION", R.string.perm_desc_bg_location);
        CURATED_DESCRIPTIONS.put("android.permission.READ_CONTACTS", R.string.perm_desc_contacts);
        CURATED_DESCRIPTIONS.put("android.permission.WRITE_CONTACTS", R.string.perm_desc_contacts);
        CURATED_DESCRIPTIONS.put("android.permission.GET_ACCOUNTS", R.string.perm_desc_contacts);
        CURATED_DESCRIPTIONS.put("android.permission.READ_CALL_LOG", R.string.perm_desc_call_log);
        CURATED_DESCRIPTIONS.put("android.permission.WRITE_CALL_LOG", R.string.perm_desc_call_log);
        CURATED_DESCRIPTIONS.put("android.permission.PROCESS_OUTGOING_CALLS", R.string.perm_desc_call_log);
        CURATED_DESCRIPTIONS.put("android.permission.CALL_PHONE", R.string.perm_desc_phone_call);
        CURATED_DESCRIPTIONS.put("android.permission.ANSWER_PHONE_CALLS", R.string.perm_desc_phone_call);
        CURATED_DESCRIPTIONS.put("android.permission.ADD_VOICEMAIL", R.string.perm_desc_phone_call);
        CURATED_DESCRIPTIONS.put("android.permission.USE_SIP", R.string.perm_desc_phone_call);
        CURATED_DESCRIPTIONS.put("android.permission.READ_PHONE_STATE", R.string.perm_desc_phone_state);
        CURATED_DESCRIPTIONS.put("android.permission.READ_PHONE_NUMBERS", R.string.perm_desc_phone_state);
        CURATED_DESCRIPTIONS.put("android.permission.MODIFY_PHONE_STATE", R.string.perm_desc_phone_state);
        CURATED_DESCRIPTIONS.put("android.permission.READ_SMS", R.string.perm_desc_sms);
        CURATED_DESCRIPTIONS.put("android.permission.SEND_SMS", R.string.perm_desc_sms);
        CURATED_DESCRIPTIONS.put("android.permission.RECEIVE_SMS", R.string.perm_desc_sms);
        CURATED_DESCRIPTIONS.put("android.permission.RECEIVE_MMS", R.string.perm_desc_sms);
        CURATED_DESCRIPTIONS.put("android.permission.RECEIVE_WAP_PUSH", R.string.perm_desc_sms);
        CURATED_DESCRIPTIONS.put("android.permission.READ_CALENDAR", R.string.perm_desc_calendar);
        CURATED_DESCRIPTIONS.put("android.permission.WRITE_CALENDAR", R.string.perm_desc_calendar);
        CURATED_DESCRIPTIONS.put("android.permission.BODY_SENSORS", R.string.perm_desc_sensors);
        CURATED_DESCRIPTIONS.put("android.permission.BODY_SENSORS_BACKGROUND", R.string.perm_desc_sensors);
        CURATED_DESCRIPTIONS.put("android.permission.MANAGE_EXTERNAL_STORAGE", R.string.perm_desc_manage_storage);
        CURATED_DESCRIPTIONS.put("android.permission.READ_EXTERNAL_STORAGE", R.string.perm_desc_storage);
        CURATED_DESCRIPTIONS.put("android.permission.WRITE_EXTERNAL_STORAGE", R.string.perm_desc_storage);
        CURATED_DESCRIPTIONS.put("android.permission.READ_MEDIA_IMAGES", R.string.perm_desc_media_read);
        CURATED_DESCRIPTIONS.put("android.permission.READ_MEDIA_VIDEO", R.string.perm_desc_media_read);
        CURATED_DESCRIPTIONS.put("android.permission.READ_MEDIA_AUDIO", R.string.perm_desc_media_read);
        CURATED_DESCRIPTIONS.put("android.permission.READ_MEDIA_VISUAL_USER_SELECTED", R.string.perm_desc_media_read);
        CURATED_DESCRIPTIONS.put("android.permission.REQUEST_INSTALL_PACKAGES", R.string.perm_desc_install_packages);
        CURATED_DESCRIPTIONS.put("android.permission.INSTALL_PACKAGES", R.string.perm_desc_install_packages);
        CURATED_DESCRIPTIONS.put("android.permission.REQUEST_DELETE_PACKAGES", R.string.perm_desc_delete_packages);
        CURATED_DESCRIPTIONS.put("android.permission.DELETE_PACKAGES", R.string.perm_desc_delete_packages);
        CURATED_DESCRIPTIONS.put("android.permission.SYSTEM_ALERT_WINDOW", R.string.perm_desc_overlay);
        CURATED_DESCRIPTIONS.put("android.permission.SYSTEM_OVERLAY_WINDOW", R.string.perm_desc_overlay);
        CURATED_DESCRIPTIONS.put("android.permission.WRITE_SETTINGS", R.string.perm_desc_write_settings);
        CURATED_DESCRIPTIONS.put("android.permission.WRITE_SECURE_SETTINGS", R.string.perm_desc_write_settings);
        CURATED_DESCRIPTIONS.put("android.permission.PACKAGE_USAGE_STATS", R.string.perm_desc_usage_stats);
        CURATED_DESCRIPTIONS.put("android.permission.CAPTURE_VIDEO_OUTPUT", R.string.perm_desc_screen_capture);
        CURATED_DESCRIPTIONS.put("android.permission.PROJECT_MEDIA", R.string.perm_desc_screen_capture);
        CURATED_DESCRIPTIONS.put("android.permission.QUERY_ALL_PACKAGES", R.string.perm_desc_query_packages);
        CURATED_DESCRIPTIONS.put("com.android.permission.GET_INSTALLED_APPS", R.string.perm_desc_query_packages);
        CURATED_DESCRIPTIONS.put("android.permission.BIND_ACCESSIBILITY_SERVICE", R.string.perm_desc_accessibility);
        CURATED_DESCRIPTIONS.put("android.permission.BIND_DEVICE_ADMIN", R.string.perm_desc_device_admin);
        CURATED_DESCRIPTIONS.put("android.permission.BIND_VPN_SERVICE", R.string.perm_desc_vpn);
        CURATED_DESCRIPTIONS.put("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", R.string.perm_desc_notif_listener);
        CURATED_DESCRIPTIONS.put("android.permission.READ_LOGS", R.string.perm_desc_read_logs);
        CURATED_DESCRIPTIONS.put("android.permission.ACCESS_SUPERUSER", R.string.perm_desc_superuser);
        CURATED_DESCRIPTIONS.put("com.noshufou.android.su.permission.SUPERUSER", R.string.perm_desc_superuser);

        CURATED_DESCRIPTIONS.put("android.permission.POST_NOTIFICATIONS", R.string.perm_desc_post_notifications);
        CURATED_DESCRIPTIONS.put("android.permission.BLUETOOTH", R.string.perm_desc_bluetooth);
        CURATED_DESCRIPTIONS.put("android.permission.BLUETOOTH_ADMIN", R.string.perm_desc_bluetooth);
        CURATED_DESCRIPTIONS.put("android.permission.BLUETOOTH_CONNECT", R.string.perm_desc_bluetooth);
        CURATED_DESCRIPTIONS.put("android.permission.BLUETOOTH_SCAN", R.string.perm_desc_bluetooth);
        CURATED_DESCRIPTIONS.put("android.permission.BLUETOOTH_ADVERTISE", R.string.perm_desc_bluetooth);
        CURATED_DESCRIPTIONS.put("android.permission.NEARBY_WIFI_DEVICES", R.string.perm_desc_nearby_wifi);
        CURATED_DESCRIPTIONS.put("android.permission.ACTIVITY_RECOGNITION", R.string.perm_desc_activity_recognition);
        CURATED_DESCRIPTIONS.put("com.google.android.gms.permission.ACTIVITY_RECOGNITION", R.string.perm_desc_activity_recognition);
        CURATED_DESCRIPTIONS.put("android.permission.MODIFY_AUDIO_SETTINGS", R.string.perm_desc_audio_settings);
        CURATED_DESCRIPTIONS.put("android.permission.FOREGROUND_SERVICE", R.string.perm_desc_foreground_service);
        CURATED_DESCRIPTIONS.put("android.permission.FOREGROUND_SERVICE_DATA_SYNC", R.string.perm_desc_foreground_sync);
        CURATED_DESCRIPTIONS.put("android.permission.RECEIVE_BOOT_COMPLETED", R.string.perm_desc_boot_completed);
        CURATED_DESCRIPTIONS.put("android.permission.KILL_BACKGROUND_PROCESSES", R.string.perm_desc_kill_bg);
        CURATED_DESCRIPTIONS.put("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", R.string.perm_desc_battery_opt);
        CURATED_DESCRIPTIONS.put("android.permission.SCHEDULE_EXACT_ALARM", R.string.perm_desc_exact_alarm);
        CURATED_DESCRIPTIONS.put("android.permission.USE_EXACT_ALARM", R.string.perm_desc_exact_alarm);
        CURATED_DESCRIPTIONS.put("android.permission.USE_FULL_SCREEN_INTENT", R.string.perm_desc_full_screen_intent);
        CURATED_DESCRIPTIONS.put("android.permission.CHANGE_WIFI_STATE", R.string.perm_desc_wifi_change);
        CURATED_DESCRIPTIONS.put("android.permission.CHANGE_NETWORK_STATE", R.string.perm_desc_wifi_change);
        CURATED_DESCRIPTIONS.put("android.permission.NFC", R.string.perm_desc_nfc);
        CURATED_DESCRIPTIONS.put("android.permission.USE_BIOMETRIC", R.string.perm_desc_biometric);
        CURATED_DESCRIPTIONS.put("android.permission.USE_FINGERPRINT", R.string.perm_desc_biometric);
        CURATED_DESCRIPTIONS.put("com.google.android.gms.permission.AD_ID", R.string.perm_desc_ad_id);
        CURATED_DESCRIPTIONS.put("android.permission.ACCESS_ADSERVICES_ATTRIBUTION", R.string.perm_desc_ad_id);
        CURATED_DESCRIPTIONS.put("android.permission.ACCESS_ADSERVICES_AD_ID", R.string.perm_desc_ad_id);
        CURATED_DESCRIPTIONS.put("android.permission.ACCESS_ADSERVICES_TOPICS", R.string.perm_desc_ad_id);
        CURATED_DESCRIPTIONS.put("android.permission.ACCESS_ADSERVICES_CUSTOM_AUDIENCE", R.string.perm_desc_ad_id);
        CURATED_DESCRIPTIONS.put("com.android.vending.BILLING", R.string.perm_desc_billing);
        CURATED_DESCRIPTIONS.put("com.android.vending.CHECK_LICENSE", R.string.perm_desc_billing);
        CURATED_DESCRIPTIONS.put("android.hardware.usb.host", R.string.perm_desc_usb_host);
        CURATED_DESCRIPTIONS.put("android.hardware.usb.accessory", R.string.perm_desc_usb_host);

        CURATED_DESCRIPTIONS.put("android.permission.INTERNET", R.string.perm_desc_internet);
        CURATED_DESCRIPTIONS.put("android.permission.ACCESS_NETWORK_STATE", R.string.perm_desc_network_state);
        CURATED_DESCRIPTIONS.put("android.permission.ACCESS_WIFI_STATE", R.string.perm_desc_wifi_state);
        CURATED_DESCRIPTIONS.put("android.permission.WAKE_LOCK", R.string.perm_desc_wake_lock);
        CURATED_DESCRIPTIONS.put("android.permission.VIBRATE", R.string.perm_desc_vibrate);
        CURATED_DESCRIPTIONS.put("com.google.android.c2dm.permission.RECEIVE", R.string.perm_desc_push);
    }

    private ApkPermissionAnalyzer() {
    }

    @NonNull
    public static List<Entry> analyze(@NonNull Context context, @Nullable PackageInfo pi) {
        if (pi == null || pi.requestedPermissions == null || pi.requestedPermissions.length == 0) {
            return Collections.emptyList();
        }
        Set<String> declaredSet = collectDeclaredNames(pi);
        Set<String> uniquePerms = new LinkedHashSet<>();
        for (String p : pi.requestedPermissions) {
            if (p != null) {
                String trimmed = p.trim();
                if (!trimmed.isEmpty()) uniquePerms.add(trimmed);
            }
        }
        List<Entry> entries = new ArrayList<>(uniquePerms.size());
        for (String perm : uniquePerms) {
            entries.add(analyzeSingle(context, perm, declaredSet));
        }
        Collections.sort(entries, (a, b) -> {
            int r = Integer.compare(a.risk.ordinal(), b.risk.ordinal());
            return r != 0 ? r : a.shortName.compareToIgnoreCase(b.shortName);
        });
        return entries;
    }

    @NonNull
    public static Set<String> collectDeclaredNames(@Nullable PackageInfo pi) {
        if (pi == null || pi.permissions == null || pi.permissions.length == 0) {
            return Collections.emptySet();
        }
        Set<String> set = new HashSet<>(pi.permissions.length);
        for (PermissionInfo info : pi.permissions) {
            if (info != null && !TextUtils.isEmpty(info.name)) {
                set.add(info.name);
            }
        }
        return set;
    }

    @NonNull
    public static Entry analyzeSingle(@NonNull Context context,
                                      @NonNull String perm,
                                      @Nullable Set<String> declaredByApkSet) {
        PackageManager pm = context.getPackageManager();
        PermissionInfo sysInfo = null;
        try {
            sysInfo = pm.getPermissionInfo(perm, 0);
        } catch (Exception ignored) {
        }
        boolean declaredByApk = declaredByApkSet != null && declaredByApkSet.contains(perm);
        String shortName = extractShortName(perm);
        Risk risk = classifyRisk(perm, sysInfo);
        String title = resolveTitle(pm, perm, shortName, sysInfo);
        String description = resolveDescription(context, pm, perm, sysInfo, declaredByApk);
        String protectionSummary = resolveProtectionSummary(context, sysInfo, declaredByApk);
        return new Entry(perm, shortName, title, description, protectionSummary, risk, declaredByApk);
    }

    @NonNull
    public static int[] countByRisk(@NonNull List<Entry> entries) {
        int high = 0;
        int medium = 0;
        int normal = 0;
        for (Entry e : entries) {
            if (e.risk == Risk.HIGH) high++;
            else if (e.risk == Risk.MEDIUM) medium++;
            else normal++;
        }
        return new int[]{high, medium, normal};
    }

    @NonNull
    public static String formatPlainSummary(@NonNull List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (i > 0) sb.append('\n');
            sb.append('[').append(e.risk.name()).append("] ").append(e.fullName);
        }
        return sb.toString();
    }

    private static boolean isLightSurface(@NonNull View view) {
        int surface = MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurface, 0xFF121212);
        return MaterialColors.isColorLight(surface);
    }

    private static int getRiskAccentColor(@NonNull View view, @NonNull Risk risk) {
        boolean light = isLightSurface(view);
        switch (risk) {
            case HIGH:
                return light ? 0xFFB3261E : 0xFFFF8A80;
            case MEDIUM:
                return light ? 0xFFB25900 : 0xFFFFCC80;
            default:
                return light ? 0xFF1E7E34 : 0xFF81C784;
        }
    }

    public static void applyBadgeStyle(@NonNull TextView badge, @NonNull Risk risk) {
        Context ctx = badge.getContext();
        badge.setText(risk.getLabel(ctx));
        boolean light = isLightSurface(badge);
        int fg = getRiskAccentColor(badge, risk);
        int bg = applyAlpha(fg, light ? 0x1F : 0x2E);
        int stroke = applyAlpha(fg, light ? 0x55 : 0x66);
        badge.setTextColor(fg);
        float density = ctx.getResources().getDisplayMetrics().density;
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(100f * density);
        gd.setColor(bg);
        gd.setStroke(Math.max(1, Math.round(density)), stroke);
        badge.setBackground(gd);
    }

    public static void applyTitleColor(@NonNull TextView titleView, @NonNull Risk risk) {
        titleView.setTextColor(getRiskAccentColor(titleView, risk));
    }

    public static void applyCardBackground(@NonNull View card, @NonNull Risk risk) {
        Context ctx = card.getContext();
        boolean light = isLightSurface(card);
        int accent = getRiskAccentColor(card, risk);
        int fill = applyAlpha(accent, light ? 0x0E : 0x16);
        int stroke = applyAlpha(accent, light ? 0x38 : 0x46);
        float density = ctx.getResources().getDisplayMetrics().density;
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(10f * density);
        gd.setColor(fill);
        gd.setStroke(Math.max(1, Math.round(density)), stroke);
        card.setBackground(gd);
    }

    public static void applyFilterChipStyle(@NonNull Chip chip, @NonNull Risk risk) {
        boolean light = isLightSurface(chip);
        int accent = getRiskAccentColor(chip, risk);
        chip.setTextColor(accent);
        chip.setCheckedIconTint(ColorStateList.valueOf(accent));
        chip.setChipStrokeColor(ColorStateList.valueOf(applyAlpha(accent, light ? 0x66 : 0x77)));
        ColorStateList bgStates = new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{applyAlpha(accent, light ? 0x26 : 0x38), applyAlpha(accent, light ? 0x0C : 0x14)}
        );
        chip.setChipBackgroundColor(bgStates);
    }

    private static int applyAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    @NonNull
    private static Risk classifyRisk(@NonNull String perm, @Nullable PermissionInfo sysInfo) {
        if (HIGH_RISK_PERMISSIONS.contains(perm)) return Risk.HIGH;
        if (MEDIUM_RISK_PERMISSIONS.contains(perm)) return Risk.MEDIUM;
        if (NORMAL_RISK_PERMISSIONS.contains(perm)) return Risk.NORMAL;

        io.github.abdurazaaqmohammed.domain.apk.PermissionRiskRules riskRules =
                PermissionRiskRules.defaultInstance;
        if (riskRules.isImplicitlyNormalPermission(perm)) {
            return Risk.NORMAL;
        }
        if (riskRules.isForegroundServicePermission(perm)) {
            return Risk.MEDIUM;
        }

        if (sysInfo != null) {
            int base = sysInfo.protectionLevel & PermissionInfo.PROTECTION_MASK_BASE;
            if (base == PermissionInfo.PROTECTION_DANGEROUS) {
                return Risk.HIGH;
            }
            if (base == PermissionInfo.PROTECTION_SIGNATURE
                    || base == PermissionInfo.PROTECTION_SIGNATURE_OR_SYSTEM
                    || (sysInfo.protectionLevel & PermissionInfo.PROTECTION_FLAG_PRIVILEGED) != 0
                    || (sysInfo.protectionLevel & PermissionInfo.PROTECTION_FLAG_APPOP) != 0) {
                return Risk.MEDIUM;
            }
            return Risk.NORMAL;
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
            return Risk.HIGH;
        }
        return Risk.NORMAL;
    }

    @NonNull
    private static String extractShortName(@NonNull String perm) {
        if (PermissionCategoryRules.defaultInstance.isHardwareFeatureName(perm)) {
            return perm.substring("android.hardware.".length()).replace('.', '_');
        }
        int dot = perm.lastIndexOf('.');
        if (dot >= 0 && dot < perm.length() - 1) {
            return perm.substring(dot + 1);
        }
        return perm;
    }

    @NonNull
    private static String resolveTitle(@NonNull PackageManager pm,
                                       @NonNull String perm,
                                       @NonNull String shortName,
                                       @Nullable PermissionInfo sysInfo) {
        if (sysInfo != null) {
            try {
                CharSequence label = sysInfo.loadLabel(pm);
                if (label != null) {
                    String s = label.toString().trim();
                    if (!s.isEmpty()
                            && !s.equals(perm)
                            && !s.startsWith("android.permission.")
                            && !s.startsWith("com.")
                            && !s.startsWith("org.")) {
                        return capitalizeFirst(s);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return humanizeShortName(shortName);
    }

    @NonNull
    private static String resolveDescription(@NonNull Context context,
                                             @NonNull PackageManager pm,
                                             @NonNull String perm,
                                             @Nullable PermissionInfo sysInfo,
                                             boolean declaredByApk) {
        if (sysInfo != null) {
            try {
                CharSequence desc = sysInfo.loadDescription(pm);
                if (desc != null) {
                    String clean = desc.toString().replaceAll("\\s+", " ").trim();
                    if (clean.length() >= 8
                            && !clean.equals(perm)
                            && !clean.startsWith("android.permission.")) {
                        return capitalizeFirst(clean);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        Integer curatedRes = CURATED_DESCRIPTIONS.get(perm);
        if (curatedRes != null) {
            return context.getString(curatedRes);
        }
        if (perm.startsWith("android.permission.FOREGROUND_SERVICE_")) {
            return context.getString(R.string.perm_desc_foreground_service);
        }
        if (perm.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")) {
            return context.getString(R.string.perm_desc_dynamic_receiver);
        }
        if (perm.endsWith(".C2D_MESSAGE")) {
            return context.getString(R.string.perm_desc_push);
        }
        if (perm.contains(".BADGE_")) {
            return context.getString(R.string.perm_desc_badge);
        }
        if (perm.startsWith("android.hardware.")) {
            return context.getString(R.string.perm_desc_hardware);
        }
        return context.getString(declaredByApk
                ? R.string.perm_desc_declared_by_apk
                : R.string.perm_desc_custom_fallback);
    }

    @NonNull
    private static String resolveProtectionSummary(@NonNull Context context,
                                                   @Nullable PermissionInfo sysInfo,
                                                   boolean declaredByApk) {
        if (sysInfo == null) {
            return context.getString(declaredByApk
                    ? R.string.perm_prot_apk_declared
                    : R.string.perm_prot_custom);
        }
        int base = sysInfo.protectionLevel & PermissionInfo.PROTECTION_MASK_BASE;
        String baseLabel;
        if (base == PermissionInfo.PROTECTION_DANGEROUS) {
            baseLabel = context.getString(R.string.perm_prot_dangerous);
        } else if (base == PermissionInfo.PROTECTION_SIGNATURE
                || base == PermissionInfo.PROTECTION_SIGNATURE_OR_SYSTEM) {
            baseLabel = context.getString(R.string.perm_prot_signature);
        } else {
            baseLabel = context.getString(R.string.perm_prot_normal);
        }

        List<String> extras = new ArrayList<>(2);
        if ((sysInfo.protectionLevel & PermissionInfo.PROTECTION_FLAG_PRIVILEGED) != 0) {
            extras.add(context.getString(R.string.perm_prot_privileged));
        }
        if ((sysInfo.protectionLevel & PermissionInfo.PROTECTION_FLAG_APPOP) != 0) {
            extras.add(context.getString(R.string.perm_prot_appop));
        }
        if (extras.isEmpty()) return baseLabel;
        return baseLabel + " (" + TextUtils.join(", ", extras) + ")";
    }

    @NonNull
    private static String humanizeShortName(@NonNull String shortName) {
        String[] parts = shortName.split("[_.]+");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            String upper = part.toUpperCase(Locale.ROOT);
            if ("WIFI".equals(upper)) {
                sb.append("Wi-Fi");
            } else if (ACRONYMS.contains(upper)) {
                sb.append(upper);
            } else {
                String lower = part.toLowerCase(Locale.ROOT);
                sb.append(Character.toUpperCase(lower.charAt(0)));
                if (lower.length() > 1) sb.append(lower.substring(1));
            }
        }
        return sb.length() == 0 ? shortName : sb.toString();
    }
    @NonNull
    private static String capitalizeFirst(@NonNull String text) {
        if (text.isEmpty()) return text;
        char first = text.charAt(0);
        if (Character.isLowerCase(first)) {
            return Character.toUpperCase(first) + text.substring(1);
        }
        return text;
    }
    /**
     * Resolves a concise, localized permission comment for manifest display,
     * preferring system-provided labels/descriptions and falling back to curated
     * descriptions. Returns {@code null} for unknown custom permissions.
     */
    @Nullable
    public static String resolveShortComment(@NonNull Context context, @NonNull String perm) {
        if (perm.trim().isEmpty()) return null;
        PackageManager pm = context.getPackageManager();
        PermissionInfo sysInfo = null;
        try {
            sysInfo = pm.getPermissionInfo(perm, 0);
        } catch (Exception ignored) {
        }
        String shortName = extractShortName(perm);
        if (sysInfo != null) {
            try {
                CharSequence label = sysInfo.loadLabel(pm);
                if (label != null) {
                    String clean = label.toString().replaceAll("\\s+", " ").trim();
                    if (!clean.isEmpty()
                            && !clean.equals(perm)
                            && !clean.equalsIgnoreCase(shortName)
                            && !clean.startsWith("android.permission.")
                            && !clean.startsWith("com.")
                            && !clean.startsWith("org.")) {
                        return capitalizeFirst(clean);
                    }
                }
            } catch (Exception ignored) {
            }
            try {
                CharSequence desc = sysInfo.loadDescription(pm);
                if (desc != null) {
                    String clean = desc.toString().replaceAll("\\s+", " ").trim();
                    if (clean.length() >= 8
                            && !clean.equals(perm)
                            && !clean.equalsIgnoreCase(shortName)
                            && !clean.startsWith("android.permission.")) {
                        int dotIdx = clean.indexOf(". ");
                        if (dotIdx > 0) {
                            clean = clean.substring(0, dotIdx + 1);
                        }
                        if (clean.length() > 140) {
                            clean = clean.substring(0, 137).trim() + "...";
                        }
                        return capitalizeFirst(clean);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        Integer curatedRes = CURATED_DESCRIPTIONS.get(perm);
        if (curatedRes != null) {
            return context.getString(curatedRes);
        }
        return null;
    }
}
