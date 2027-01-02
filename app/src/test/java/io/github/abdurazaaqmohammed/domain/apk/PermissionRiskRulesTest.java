package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.PermissionRiskRules;

public class PermissionRiskRulesTest {
    private static final PermissionRiskRules R = PermissionRiskRules.defaultInstance;

    @Test
    public void implicitNormalChecks() {
        assertTrue(R.isImplicitlyNormalPermission("com.x.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"));
        assertTrue(R.isImplicitlyNormalPermission("com.x.C2D_MESSAGE"));
        assertTrue(R.isImplicitlyNormalPermission("com.x.BADGE_PROVIDE"));
        assertFalse(R.isImplicitlyNormalPermission("android.permission.CAMERA"));
    }

    @Test
    public void foregroundServiceChecks() {
        assertTrue(R.isForegroundServicePermission("android.permission.FOREGROUND_SERVICE_CAMERA"));
        assertFalse(R.isForegroundServicePermission("android.permission.FOREGROUND_SERVICE"));
        assertFalse(R.isForegroundServicePermission(null));
    }

    @Test
    public void protectionLevelBitsMatchAndroidConstants() {
        assertEquals(PermissionRiskRules.RISK_HIGH, R.classifyByProtectionLevel(1));
        assertEquals(PermissionRiskRules.RISK_MEDIUM, R.classifyByProtectionLevel(2));
        assertEquals(PermissionRiskRules.RISK_MEDIUM, R.classifyByProtectionLevel(3));
        assertEquals(PermissionRiskRules.RISK_MEDIUM, R.classifyByProtectionLevel(16));
        assertEquals(PermissionRiskRules.RISK_MEDIUM, R.classifyByProtectionLevel(64));
        assertEquals(PermissionRiskRules.RISK_NORMAL, R.classifyByProtectionLevel(0));
        assertEquals(PermissionRiskRules.RISK_NORMAL, R.classifyByProtectionLevel(4));
    }

    @Test
    public void highRiskNameHeuristics() {
        assertTrue(R.looksHighRiskByName("android.permission.SUPERUSER"));
        assertTrue(R.looksHighRiskByName("com.x.install_package_hook"));
        assertTrue(R.looksHighRiskByName("android.permission.READ_SMS"));
        assertFalse(R.looksHighRiskByName("android.permission.INTERNET"));
    }
}
