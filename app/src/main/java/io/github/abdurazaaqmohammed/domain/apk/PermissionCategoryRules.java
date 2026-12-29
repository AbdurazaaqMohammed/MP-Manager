package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Pure string classification rules for permission names.
 * These rules came from ApkPermissionAnalyzer. Each method cites the
 * original line number.
 * This class uses no imports. It uses only java.lang String methods.
 */
public final class PermissionCategoryRules {

    public static final PermissionCategoryRules defaultInstance = new PermissionCategoryRules();

    private PermissionCategoryRules() {
    }

    /**
     * Return true when the name is a hardware feature name with a feature
     * part after the prefix.
     * Original check: line 515 of ApkPermissionAnalyzer.java.
     */
    public boolean isHardwareFeatureName(String perm) {
        return perm != null
                && perm.startsWith("android.hardware.")
                && perm.length() > "android.hardware.".length();
    }

    /**
     * Return true when the name has none of the three known prefixes.
     * Original check: lines 537-539 of ApkPermissionAnalyzer.java.
     * The same predicate also appears at lines 678-680.
     */
    public boolean isUnknownVendorName(String name) {
        return name != null
                && !name.startsWith("android.permission.")
                && !name.startsWith("com.")
                && !name.startsWith("org.");
    }

    /**
     * Return true when the name starts with the hardware prefix.
     * Original check: line 585 of ApkPermissionAnalyzer.java.
     */
    public boolean startsWithHardwarePrefix(String perm) {
        return perm != null && perm.startsWith("android.hardware.");
    }
}
