package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.PermissionRiskRules;

/**
 * Behavior tests for PermissionRiskRules.
 * Each test names one rule and one decision boundary.
 * The tests use no Android types and no project services.
 */
public class PermissionRiskRulesBehaviorTest {

    private static final PermissionRiskRules RULES = PermissionRiskRules.defaultInstance;

    @Test
    public void implicitNormalPermissionMatchesLibraryMarkerSuffixesAndBadgeSubstring() {
        assertTrue(RULES.isImplicitlyNormalPermission(
                "com.example.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"));
        assertTrue(RULES.isImplicitlyNormalPermission("com.example.C2D_MESSAGE"));
        assertTrue(RULES.isImplicitlyNormalPermission("com.example.BADGE_PROVIDE"));
        // The badge marker needs a leading dot and a trailing underscore.
        assertTrue(RULES.isImplicitlyNormalPermission("com.BADGE_ICON"));
        assertFalse(RULES.isImplicitlyNormalPermission("BADGE_ICON"));
        assertFalse(RULES.isImplicitlyNormalPermission("com.example.BADGE"));
        assertFalse(RULES.isImplicitlyNormalPermission("android.permission.CAMERA"));
        assertFalse(RULES.isImplicitlyNormalPermission(null));
    }

    @Test
    public void foregroundServicePermissionRequiresFullPrefixWithTrailingUnderscore() {
        assertTrue(RULES.isForegroundServicePermission(
                "android.permission.FOREGROUND_SERVICE_CAMERA"));
        assertTrue(RULES.isForegroundServicePermission(
                "android.permission.FOREGROUND_SERVICE_"));
        // A bare prefix without the trailing underscore is not a match.
        assertFalse(RULES.isForegroundServicePermission(
                "android.permission.FOREGROUND_SERVICE"));
        assertFalse(RULES.isForegroundServicePermission("com.example.FOREGROUND_SERVICE_X"));
        assertFalse(RULES.isForegroundServicePermission(null));
    }

    @Test
    public void protectionLevelBaseBitsSelectHighMediumOrNormalRisk() {
        // Base bit 1 means a dangerous permission.
        assertEquals(PermissionRiskRules.RISK_HIGH, RULES.classifyByProtectionLevel(1));
        // Base bits 2 and 3 mean signature protection.
        assertEquals(PermissionRiskRules.RISK_MEDIUM, RULES.classifyByProtectionLevel(2));
        assertEquals(PermissionRiskRules.RISK_MEDIUM, RULES.classifyByProtectionLevel(3));
        // Base bits 0, 4, and 15 mean normal or unknown protection.
        assertEquals(PermissionRiskRules.RISK_NORMAL, RULES.classifyByProtectionLevel(0));
        assertEquals(PermissionRiskRules.RISK_NORMAL, RULES.classifyByProtectionLevel(4));
        assertEquals(PermissionRiskRules.RISK_NORMAL, RULES.classifyByProtectionLevel(15));
    }

    @Test
    public void privilegedAndAppopFlagsEscalateNonDangerousBaseToMediumRisk() {
        // The privileged flag escalates a normal base to medium risk.
        assertEquals(PermissionRiskRules.RISK_MEDIUM, RULES.classifyByProtectionLevel(16));
        // The app-op flag escalates a normal base to medium risk.
        assertEquals(PermissionRiskRules.RISK_MEDIUM, RULES.classifyByProtectionLevel(64));
        // Both flags together keep the medium result.
        assertEquals(PermissionRiskRules.RISK_MEDIUM, RULES.classifyByProtectionLevel(16 | 64));
        // A dangerous base keeps the high result even with the flags set.
        assertEquals(PermissionRiskRules.RISK_HIGH, RULES.classifyByProtectionLevel(1 | 16));
        assertEquals(PermissionRiskRules.RISK_HIGH, RULES.classifyByProtectionLevel(1 | 64));
    }

    @Test
    public void highRiskNameScanIsCaseInsensitiveAndNullSafe() {
        assertTrue(RULES.looksHighRiskByName("android.permission.SUPERUSER"));
        assertTrue(RULES.looksHighRiskByName("com.example.my.root.access"));
        assertTrue(RULES.looksHighRiskByName("com.example.install_package_hook"));
        assertTrue(RULES.looksHighRiskByName("com.example.DELETE_PACKAGES"));
        assertTrue(RULES.looksHighRiskByName("com.example.OVERLAY_MANAGER"));
        assertTrue(RULES.looksHighRiskByName("com.example.GET_INSTALLED_APPS_INFO"));
        assertTrue(RULES.looksHighRiskByName("android.permission.READ_SMS"));
        assertTrue(RULES.looksHighRiskByName("android.permission.CALL_LOG"));
        assertTrue(RULES.looksHighRiskByName("com.example.accessibility.service"));
        // The root marker needs a leading dot.
        assertFalse(RULES.looksHighRiskByName("com.example.MYROOT.permission"));
        // Substring matching needs the exact token shape.
        assertFalse(RULES.looksHighRiskByName("com.example.READ_MESSAGES"));
        assertFalse(RULES.looksHighRiskByName("android.permission.INTERNET"));
        assertFalse(RULES.looksHighRiskByName(null));
    }
}
