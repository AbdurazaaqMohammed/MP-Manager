package io.github.abdurazaaqmohammed.domain.privacy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Locale;

import org.junit.Test;
import io.github.abdu.domain.privacy.DetectedThreat;
import io.github.abdu.domain.privacy.PrivacyFindingText;

/**
 * Pins every DetectedThreat.Finding title and rendered description (card N13).
 *
 * <p>Titles mirror the emitter sites: PrivacyScannerEngine.scanClass and
 * NativeLibAuditor.auditNativeLibs. Descriptions are asserted against the
 * domain renderer PrivacyFindingText.describe. The audit UI keys on the
 * title substrings pinned below (PrivacyAuditDialog legacy fallback mapping).</p>
 */
public class PrivacyFindingTitlePinningTest {

    private static final String DETAIL = "fixture-detail";

    @Test
    public void findingCountIsPinned() {
        assertEquals("New Finding constant: add a title and description pin row",
                20, DetectedThreat.Finding.values().length);
    }

    @Test
    public void describeRendersExactPinnedTextPerFinding() {
        assertEquals("App embeds third-party user behavior and analytics tracking SDK.",
                describe(DetectedThreat.Finding.TRACKER_SDK_EMBEDDED));
        assertEquals("Background telemetry worker subclass whose doWork() can be neutralized to success.",
                describe(DetectedThreat.Finding.TELEMETRY_WORKER));
        assertEquals("AI eligibility evaluation returning a SavX state (stubbed to NOT_ELIGIBLE when that field exists).",
                describe(DetectedThreat.Finding.AI_ELIGIBILITY_SAVX));
        assertEquals("AI eligibility gate returning a boolean (stubbed to false).",
                describe(DetectedThreat.Finding.AI_ELIGIBILITY_BOOLEAN));
        assertEquals("AI assistant tab/activity ingress point (neutralized to a no-op).",
                describe(DetectedThreat.Finding.AI_TAB_INGRESS));
        assertEquals("AI/LLM endpoint string sinkholed to loopback: " + DETAIL,
                describe(DetectedThreat.Finding.AI_ENDPOINT_DOMAIN));
        assertEquals("Telemetry/analytics endpoint string sinkholed to loopback: " + DETAIL,
                describe(DetectedThreat.Finding.TELEMETRY_ENDPOINT_DOMAIN));
        assertEquals("Reads the hardware serial number field.",
                describe(DetectedThreat.Finding.SERIAL_FIELD_READ));
        assertEquals("Queries hardware identifier (IMEI, SIM serial, or phone number).",
                describe(DetectedThreat.Finding.TELEPHONY_IDENTIFIER_READ));
        assertEquals("Fetches persistent advertising identifier used for ad targeting.",
                describe(DetectedThreat.Finding.ADVERTISING_ID_QUERY));
        assertEquals("Reads permanent Android hardware device ID.",
                describe(DetectedThreat.Finding.ANDROID_ID_QUERY));
        assertEquals("Queries DRM security level or hardware-backed device unique ID.",
                describe(DetectedThreat.Finding.DRM_DEVICE_FINGERPRINT));
        assertEquals("Snoops on other installed applications on the user's device.",
                describe(DetectedThreat.Finding.INSTALLED_PACKAGES_ENUMERATION));
        assertEquals("Checks if ADB debugging or developer settings are active.",
                describe(DetectedThreat.Finding.DEVELOPER_MODE_ADB_DETECTION));
        assertEquals("Inspects system build properties to detect rooted or debuggable ROM.",
                describe(DetectedThreat.Finding.SYSTEM_PROPERTY_PROBE));
        assertEquals("Spawns Linux shell process, commonly used to probe su/mount/getprop.",
                describe(DetectedThreat.Finding.COMMAND_EXECUTION_PROBE));
        assertEquals("Logs debug/PII information to system logcat in production.",
                describe(DetectedThreat.Finding.LOG_LEAK));
        assertEquals("Queries the hardware serial number.",
                describe(DetectedThreat.Finding.SERIAL_METHOD_QUERY));
        assertEquals("Queries the Wi-Fi MAC address used for fingerprinting.",
                describe(DetectedThreat.Finding.WIFI_MAC_QUERY));
        assertEquals("Compiled native ELF library probes Linux system paths or root binaries via C/C++: " + DETAIL,
                describe(DetectedThreat.Finding.NATIVE_ENV_PROBE));
    }

    @Test
    public void titlesCarryTheUiKeySubstrings() {
        assertTitleKeys(DetectedThreat.Finding.TELEPHONY_IDENTIFIER_READ,
                "Telephony Identifier Read (getDeviceId)", "telephony");
        assertTitleKeys(DetectedThreat.Finding.ADVERTISING_ID_QUERY,
                "Google Advertising ID Query", "advertising id");
        assertTitleKeys(DetectedThreat.Finding.ANDROID_ID_QUERY,
                "Android ID Query (Settings.Secure)", "android id");
        assertTitleKeys(DetectedThreat.Finding.SERIAL_FIELD_READ,
                "Hardware Serial (Build.SERIAL)", "serial");
        assertTitleKeys(DetectedThreat.Finding.SERIAL_METHOD_QUERY,
                "Hardware Serial (Build.getSerial)", "serial");
        assertTitleKeys(DetectedThreat.Finding.WIFI_MAC_QUERY,
                "WiFi MAC Address (WifiInfo.getMacAddress)", "wifi", "mac address");
        assertTitleKeys(DetectedThreat.Finding.AI_ELIGIBILITY_SAVX,
                "AI Eligibility (SavX)", "eligibility");
        assertTitleKeys(DetectedThreat.Finding.AI_ELIGIBILITY_BOOLEAN,
                "AI Eligibility (boolean)", "eligibility");
        assertTitleKeys(DetectedThreat.Finding.AI_TAB_INGRESS,
                "AI Tab Ingress (showAiTab)", "tab", "ingress");
        assertTitleKeys(DetectedThreat.Finding.AI_ENDPOINT_DOMAIN,
                "AI Endpoint Domain", "ai endpoint");
        assertTitleKeys(DetectedThreat.Finding.TELEMETRY_ENDPOINT_DOMAIN,
                "Telemetry Endpoint Domain", "telemetry endpoint");
        assertTitleKeys(DetectedThreat.Finding.DRM_DEVICE_FINGERPRINT,
                "DRM / Widevine Device Fingerprinting", "drm", "widevine");
        assertTitleKeys(DetectedThreat.Finding.INSTALLED_PACKAGES_ENUMERATION,
                "Installed Packages Enumeration", "installed packages");
        assertTitleKeys(DetectedThreat.Finding.COMMAND_EXECUTION_PROBE,
                "Command Execution / Shell Probe", "command execution");
        assertTitleKeys(DetectedThreat.Finding.DEVELOPER_MODE_ADB_DETECTION,
                "Developer Mode / ADB Detection (adb_enabled)", "developer mode");
        assertTitleKeys(DetectedThreat.Finding.SYSTEM_PROPERTY_PROBE,
                "System Property Root/Debug Probe (ro.debuggable)", "system property");
        // Steps 3-4: no UI key substring yet; pin the rendering prefix only.
        assertTitlePrefix(DetectedThreat.Finding.TRACKER_SDK_EMBEDDED,
                "Third-Party Telemetry SDK: AppsFlyer", "third-party telemetry sdk");
        assertTitlePrefix(DetectedThreat.Finding.TELEMETRY_WORKER,
                "WorkManager Telemetry Worker", "workmanager telemetry worker");
        assertTitlePrefix(DetectedThreat.Finding.LOG_LEAK,
                "Debug Log Leak (android.util.Log.d)", "debug log leak");
        assertTitlePrefix(DetectedThreat.Finding.NATIVE_ENV_PROBE,
                "Native Binary Root / Environment Probe (/system/bin/su)",
                "native binary root / environment probe");
    }

    private static String describe(DetectedThreat.Finding finding) {
        return PrivacyFindingText.describe(new DetectedThreat(
                DetectedThreat.Category.DOMAIN, finding, DETAIL,
                "fixture-title", "Ltest/Class;", "m",
                DetectedThreat.ExcisionType.NOP_INVOKE, false));
    }

    private static void assertTitleKeys(DetectedThreat.Finding finding, String title, String... keys) {
        String lower = title.toLowerCase(Locale.ROOT);
        for (String key : keys) {
            assertTrue(finding + " title \"" + title + "\" lacks UI key \"" + key + "\"",
                    lower.contains(key));
        }
    }

    private static void assertTitlePrefix(DetectedThreat.Finding finding, String title, String prefix) {
        assertTrue(finding + " title \"" + title + "\" lacks pinned prefix \"" + prefix + "\"",
                title.toLowerCase(Locale.ROOT).startsWith(prefix));
    }
}
