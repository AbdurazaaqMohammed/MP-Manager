package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.apk.tools.ApkPackageSummary;
import io.github.abdu.domain.apk.tools.ApkPackageSummary;
import io.github.abdu.domain.apk.tools.ApkPackageSummary;
import io.github.abdu.domain.apk.tools.ApkPackageSummary;
import io.github.abdu.domain.apk.tools.ApkPackageSummary;
import io.github.abdu.domain.apk.tools.ApkPackageSummary;
import io.github.abdu.domain.apk.tools.ApkPackageSummary;
import io.github.abdu.domain.apk.tools.ApkPackageSummary;

public class ApkPackageSummaryTest {

    @Test
    public void null_defaults() {
        ApkPackageSummary bare = new ApkPackageSummary(null, null, null, 0L, 0, 0, null, false, false, null);
        assertEquals("", bare.label());
        assertEquals("", bare.packageName());
        assertEquals("", bare.versionName());
        assertTrue(bare.requestedPermissions().isEmpty());
        assertEquals(false, bare.installed());
        assertEquals(false, bare.downgrade());
    }

    @Test
    public void defense_and_roundtrip() {
        List<String> perms = new ArrayList<>();
        perms.add("android.permission.camera");
        ApkPackageSummary s = new ApkPackageSummary("App", "com.a", "1.2.3", 45L, 34, 24,
                perms, true, true, "1.2.2");
        perms.add("leak");
        assertEquals(1, s.requestedPermissions().size());
        assertEquals("android.permission.camera", s.requestedPermissions().get(0));
        try {
            s.requestedPermissions().add("x");
            fail("requestedPermissions must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
        assertEquals("App", s.label());
        assertEquals("com.a", s.packageName());
        assertEquals("1.2.3", s.versionName());
        assertEquals(45L, s.versionCode());
        assertEquals(34, s.targetSdk());
        assertEquals(24, s.minSdk());
        assertEquals(true, s.installed());
        assertEquals(true, s.downgrade());
        assertEquals("1.2.2", s.installedVersion());
    }
}