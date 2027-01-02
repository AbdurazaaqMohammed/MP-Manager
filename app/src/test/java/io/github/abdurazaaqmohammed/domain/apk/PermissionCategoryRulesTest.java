package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.PermissionCategoryRules;

public class PermissionCategoryRulesTest {
    private static final PermissionCategoryRules R = PermissionCategoryRules.defaultInstance;

    @Test
    public void hardwareFeatureNameNeedsSuffix() {
        assertTrue(R.isHardwareFeatureName("android.hardware.camera"));
        assertFalse(R.isHardwareFeatureName("android.hardware."));
        assertFalse(R.isHardwareFeatureName("android.permission.CAMERA"));
        assertFalse(R.isHardwareFeatureName(null));
    }

    @Test
    public void unknownVendorRejectsStandardPrefixes() {
        assertTrue(R.isUnknownVendorName("custom.feature"));
        assertFalse(R.isUnknownVendorName("android.permission.CAMERA"));
        assertFalse(R.isUnknownVendorName("com.example.PERM"));
        assertFalse(R.isUnknownVendorName("org.example.PERM"));
        assertFalse(R.isUnknownVendorName(null));
    }

    @Test
    public void hardwarePrefixMatchesBarePrefixToo() {
        assertTrue(R.startsWithHardwarePrefix("android.hardware."));
        assertTrue(R.startsWithHardwarePrefix("android.hardware.gps"));
        assertFalse(R.startsWithHardwarePrefix("com.hardware.gps"));
        assertFalse(R.startsWithHardwarePrefix(null));
    }
}
