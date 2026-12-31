package io.github.abdurazaaqmohammed.feature.apk;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Permission risk catalogs for {@link ApkPermissionAnalysis}.
 * Constants moved verbatim from ui/apk/ApkPermissionAnalyzer; the sets and
 * the curated description map are package-private for the analyzer only.
 */
final class ApkPermissionCatalog {

    private ApkPermissionCatalog() {
    }

    static final Set<String> HIGH_RISK_PERMISSIONS = new HashSet<>(Arrays.asList(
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

    static final Set<String> MEDIUM_RISK_PERMISSIONS = new HashSet<>(Arrays.asList(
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

    static final Set<String> NORMAL_RISK_PERMISSIONS = new HashSet<>(Arrays.asList(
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

    static final Set<String> ACRONYMS = new HashSet<>(Arrays.asList(
            "SMS", "MMS", "NFC", "VPN", "GPS", "USB", "ID", "SIP", "IR",
            "BLE", "UID", "IMEI", "MAC", "AI", "UI", "SIM", "AD", "LTE",
            "DRM", "DNS", "APK", "WAP"
    ));

    static final Map<String, Integer> CURATED_DESCRIPTIONS = new HashMap<>();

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
}
