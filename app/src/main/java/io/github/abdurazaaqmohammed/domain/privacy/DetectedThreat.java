package io.github.abdurazaaqmohammed.domain.privacy;

import java.io.Serializable;

/**
 * Represents a privacy or tracking threat identified during DEX/APK static analysis.
 */
public class DetectedThreat implements Serializable {

    public enum Category {
        HARDWARE_FINGERPRINT,
        SURVEILLANCE,
        TRACKER_SDK,
        LOG_LEAK,
        AI,
        DOMAIN,
        WORKER
    }

    public enum ExcisionType {
        NOP_INVOKE,
        BLANK_RETURN_STRING,
        FORCE_BOOLEAN_TRUE,
        FORCE_INT_ZERO,
        MANIFEST_STRIP,
        /** Audit-only finding: listed for the user but never selectable for excision. */
        AUDIT_ONLY
    }

    public enum Finding {
        TRACKER_SDK_EMBEDDED,
        TELEMETRY_WORKER,
        AI_ELIGIBILITY_SAVX,
        AI_ELIGIBILITY_BOOLEAN,
        AI_TAB_INGRESS,
        AI_ENDPOINT_DOMAIN,
        TELEMETRY_ENDPOINT_DOMAIN,
        SERIAL_FIELD_READ,
        TELEPHONY_IDENTIFIER_READ,
        ADVERTISING_ID_QUERY,
        ANDROID_ID_QUERY,
        DRM_DEVICE_FINGERPRINT,
        INSTALLED_PACKAGES_ENUMERATION,
        DEVELOPER_MODE_ADB_DETECTION,
        SYSTEM_PROPERTY_PROBE,
        COMMAND_EXECUTION_PROBE,
        LOG_LEAK,
        SERIAL_METHOD_QUERY,
        WIFI_MAC_QUERY,
        NATIVE_ENV_PROBE
    }

    public final Category category;
    public final Finding finding;
    public final String detail;
    public final String title;
    public final String description;
    public final String targetClass;
    public final String targetMethod;
    public final ExcisionType excisionType;
    public final boolean requiresRoot;
    public boolean selectedForExcision = true;
    public int occurrences = 1;

    public DetectedThreat(Category category, String title, String description,
                          String targetClass, String targetMethod,
                          ExcisionType excisionType, boolean requiresRoot) {
        this(category, null, null, title, description, targetClass, targetMethod,
                excisionType, requiresRoot);
    }

    public DetectedThreat(Category category, Finding finding, String detail,
                          String title, String targetClass, String targetMethod,
                          ExcisionType excisionType, boolean requiresRoot) {
        this(category, finding, detail, title, null, targetClass, targetMethod,
                excisionType, requiresRoot);
    }

    private DetectedThreat(Category category, Finding finding, String detail,
                           String title, String description,
                           String targetClass, String targetMethod,
                           ExcisionType excisionType, boolean requiresRoot) {
        this.category = category;
        this.finding = finding;
        this.detail = detail;
        this.title = title;
        this.description = description;
        this.targetClass = targetClass;
        this.targetMethod = targetMethod;
        this.excisionType = excisionType;
        this.requiresRoot = requiresRoot;
    }

    public String getRootBadge() {
        return requiresRoot ? "[Requires Root]" : "[Non-Root]";
    }

    @Override
    public String toString() {
        return String.format("%s %s (%s::%s) - %d occurrences",
                getRootBadge(), title, targetClass, targetMethod, occurrences);
    }
}
