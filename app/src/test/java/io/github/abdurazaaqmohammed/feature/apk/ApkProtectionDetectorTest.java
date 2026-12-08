package io.github.abdurazaaqmohammed.feature.apk;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ApkProtectionDetectorTest {

    @Test
    public void detectsExtendedPackersAndProtectors() {
        ApkProtectionDetector.Result result = ApkProtectionDetector.detectFromEntryPaths(Arrays.asList(
                "lib/arm64-v8a/libpairipx.so",
                "assets/dp.arm-v8.so.dat",
                "lib/armeabi-v7a/libshield.so",
                "lib/arm64-v8a/libcovault-appsec.so",
                "lib/arm64-v8a/libliapp.so",
                "lib/arm64-v8a/libappguard.so",
                "lib/arm64-v8a/libkwscmm.so",
                "lib/armeabi-v7a/libapkprotect2.so",
                "assets/ijiami.dat",
                "assets/mix.dex"
        ));

        assertTrue(result.isProtected);
        assertTrue(result.protections.contains("Google加固 (PairIP)"));
        assertTrue(result.protections.contains("DexProtector"));
        assertTrue(result.protections.contains("Promon SHIELD"));
        assertTrue(result.protections.contains("AppSealing"));
        assertTrue(result.protections.contains("LIAPP"));
        assertTrue(result.protections.contains("AppGuard"));
        assertTrue(result.protections.contains("KiwiSec"));
        assertTrue(result.protections.contains("APKProtect"));
        assertTrue(result.protections.contains("Ijiami"));
        assertTrue(result.protections.contains("Tencent Legu"));
    }

    @Test
    public void returnsEmptyForUnprotectedApkEntries() {
        ApkProtectionDetector.Result result = ApkProtectionDetector.detectFromEntryPaths(Arrays.asList(
                "AndroidManifest.xml",
                "classes.dex",
                "resources.arsc",
                "res/layout/activity_main.xml"
        ));
        assertFalse(result.isProtected);
        assertEquals(Collections.emptyList(), result.protections);
    }
}
