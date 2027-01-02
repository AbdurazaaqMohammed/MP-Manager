package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.PermissionCategoryRules;

/**
 * Behavior tests for PermissionCategoryRules.
 * Each test names one rule and one decision boundary.
 * The tests use no Android types and no project services.
 */
public class PermissionCategoryRulesBehaviorTest {

    private static final PermissionCategoryRules RULES =
            PermissionCategoryRules.defaultInstance;

    @Test
    public void hardwareFeatureNameRequiresFeatureTextAfterPrefix() {
        assertTrue(RULES.isHardwareFeatureName("android.hardware.camera"));
        assertTrue(RULES.isHardwareFeatureName("android.hardware.sensor.light"));
        assertFalse(RULES.isHardwareFeatureName("android.hardware."));
        assertFalse(RULES.isHardwareFeatureName("android.permission.CAMERA"));
        assertFalse(RULES.isHardwareFeatureName("com.hardware.camera"));
    }

    @Test
    public void hardwarePrefixAcceptsBarePrefixAndFullFeatureNames() {
        assertTrue(RULES.startsWithHardwarePrefix("android.hardware."));
        assertTrue(RULES.startsWithHardwarePrefix("android.hardware.gps"));
        assertFalse(RULES.startsWithHardwarePrefix("android.hardware"));
        assertFalse(RULES.startsWithHardwarePrefix("com.hardware.gps"));
    }

    @Test
    public void unknownVendorNameRejectsTheThreeStandardPrefixes() {
        assertFalse(RULES.isUnknownVendorName("android.permission.CAMERA"));
        assertFalse(RULES.isUnknownVendorName("com.example.PERM"));
        assertFalse(RULES.isUnknownVendorName("org.example.PERM"));
        assertTrue(RULES.isUnknownVendorName("vendor.feature.CUSTOM"));
    }

    @Test
    public void unknownVendorNameTreatsBareVendorTokenAsUnknown() {
        assertTrue(RULES.isUnknownVendorName("com"));
        assertTrue(RULES.isUnknownVendorName("org"));
        assertTrue(RULES.isUnknownVendorName("android.permission"));
        assertTrue(RULES.isUnknownVendorName(""));
    }

    @Test
    public void allRulesRejectNullNames() {
        assertFalse(RULES.isHardwareFeatureName(null));
        assertFalse(RULES.startsWithHardwarePrefix(null));
        assertFalse(RULES.isUnknownVendorName(null));
    }
}