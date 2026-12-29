package io.github.abdurazaaqmohammed.domain.apk;

import java.util.Locale;

/** Permission risk predicates mirroring ApkPermissionAnalyzer lines 475-508. */
public final class PermissionRiskRules {

    public static final PermissionRiskRules defaultInstance = new PermissionRiskRules();

    public static final int RISK_NORMAL = 0;
    public static final int RISK_MEDIUM = 1;
    public static final int RISK_HIGH = 2;

    // Exact android.content.pm.PermissionInfo constants (verified via javap).
    private static final int PROTECTION_MASK_BASE = 15;
    private static final int PROTECTION_DANGEROUS = 1;
    private static final int PROTECTION_SIGNATURE = 2;
    private static final int PROTECTION_SIGNATURE_OR_SYSTEM = 3;
    private static final int PROTECTION_FLAG_PRIVILEGED = 16;
    private static final int PROTECTION_FLAG_APPOP = 64;

    private PermissionRiskRules() {
    }

    /** Lines 475-478 implicit normal permission suffix/pattern check. */
    public boolean isImplicitlyNormalPermission(String perm) {
        if (perm == null) return false;
        return perm.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
                || perm.endsWith(".C2D_MESSAGE")
                || perm.contains(".BADGE_");
    }

    /** Line 481 foreground service prefix check. */
    public boolean isForegroundServicePermission(String perm) {
        return perm != null && perm.startsWith("android.permission.FOREGROUND_SERVICE_");
    }

    /** Lines 485-495 protectionLevel bit classification (caller passes sysInfo.protectionLevel). */
    public int classifyByProtectionLevel(int protectionLevel) {
        int base = protectionLevel & PROTECTION_MASK_BASE;
        if (base == PROTECTION_DANGEROUS) {
            return RISK_HIGH;
        }
        if (base == PROTECTION_SIGNATURE
                || base == PROTECTION_SIGNATURE_OR_SYSTEM
                || (protectionLevel & PROTECTION_FLAG_PRIVILEGED) != 0
                || (protectionLevel & PROTECTION_FLAG_APPOP) != 0) {
            return RISK_MEDIUM;
        }
        return RISK_NORMAL;
    }

    /** Lines 498-508 high-risk name substring heuristics. */
    public boolean looksHighRiskByName(String perm) {
        if (perm == null) return false;
        String upper = perm.toUpperCase(Locale.ROOT);
        return upper.contains("SUPERUSER")
                || upper.contains(".ROOT")
                || upper.contains("INSTALL_PACKAGE")
                || upper.contains("DELETE_PACKAGE")
                || upper.contains("OVERLAY")
                || upper.contains("GET_INSTALLED_APPS")
                || upper.contains("READ_SMS")
                || upper.contains("CALL_LOG")
                || upper.contains("ACCESSIBILITY");
    }
}
