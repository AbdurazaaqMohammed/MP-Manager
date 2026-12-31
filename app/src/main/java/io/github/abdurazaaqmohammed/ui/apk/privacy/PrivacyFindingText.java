package io.github.abdurazaaqmohammed.ui.apk.privacy;

import io.github.abdurazaaqmohammed.domain.privacy.DetectedThreat;

/**
 * Renders the user-facing description prose for typed privacy findings.
 */
public final class PrivacyFindingText {

    private PrivacyFindingText() {}

    /**
     * Returns the rendered description. Legacy threats keep their stored prose.
     */
    public static String description(DetectedThreat t) {
        if (t.finding == null) {
            return t.description;
        }
        return switch (t.finding) {
            case TRACKER_SDK_EMBEDDED -> "App embeds third-party user behavior and analytics tracking SDK.";
            case TELEMETRY_WORKER -> "Background telemetry worker subclass whose doWork() can be neutralized to success.";
            case AI_ELIGIBILITY_SAVX -> "AI eligibility evaluation returning a SavX state (stubbed to NOT_ELIGIBLE when that field exists).";
            case AI_ELIGIBILITY_BOOLEAN -> "AI eligibility gate returning a boolean (stubbed to false).";
            case AI_TAB_INGRESS -> "AI assistant tab/activity ingress point (neutralized to a no-op).";
            case AI_ENDPOINT_DOMAIN -> "AI/LLM endpoint string sinkholed to loopback: " + t.detail;
            case TELEMETRY_ENDPOINT_DOMAIN -> "Telemetry/analytics endpoint string sinkholed to loopback: " + t.detail;
            case SERIAL_FIELD_READ -> "Reads the hardware serial number field.";
            case TELEPHONY_IDENTIFIER_READ -> "Queries hardware identifier (IMEI, SIM serial, or phone number).";
            case ADVERTISING_ID_QUERY -> "Fetches persistent advertising identifier used for ad targeting.";
            case ANDROID_ID_QUERY -> "Reads permanent Android hardware device ID.";
            case DRM_DEVICE_FINGERPRINT -> "Queries DRM security level or hardware-backed device unique ID.";
            case INSTALLED_PACKAGES_ENUMERATION -> "Snoops on other installed applications on the user's device.";
            case DEVELOPER_MODE_ADB_DETECTION -> "Checks if ADB debugging or developer settings are active.";
            case SYSTEM_PROPERTY_PROBE -> "Inspects system build properties to detect rooted or debuggable ROM.";
            case COMMAND_EXECUTION_PROBE -> "Spawns Linux shell process, commonly used to probe su/mount/getprop.";
            case LOG_LEAK -> "Logs debug/PII information to system logcat in production.";
            case SERIAL_METHOD_QUERY -> "Queries the hardware serial number.";
            case WIFI_MAC_QUERY -> "Queries the Wi-Fi MAC address used for fingerprinting.";
            case NATIVE_ENV_PROBE -> "Compiled native ELF library probes Linux system paths or root binaries via C/C++: " + t.detail;
        };
    }
}