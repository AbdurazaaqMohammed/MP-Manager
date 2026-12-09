package io.github.abdurazaaqmohammed.feature.apk;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ApkProtectionDetectorTest {

    @Test
    public void cleanArchiveReturnsUnprotected() {
        ApkProtectionDetector.Result result = ApkProtectionDetector.detectFromEntryPaths(
                Arrays.asList("AndroidManifest.xml", "classes.dex", "resources.arsc", "res/layout/main.xml"));
        assertFalse(result.isProtected);
        assertTrue(result.protections.isEmpty());
    }

    @Test
    public void detectsExpandedPackersAndProtectors() {
        assertTrue(ApkProtectionDetector.detectFromEntryPaths(Collections.singletonList("assets/dp.arm64.bin"))
                .protections.contains("DexProtector"));
        assertTrue(ApkProtectionDetector.detectFromEntryPaths(Collections.singletonList("lib/arm64-v8a/libshield.so"))
                .protections.contains("Promon SHIELD"));
        assertTrue(ApkProtectionDetector.detectFromEntryPaths(Collections.singletonList("lib/arm64-v8a/libcovault-appsec.so"))
                .protections.contains("AppSealing"));
        assertTrue(ApkProtectionDetector.detectFromEntryPaths(Collections.singletonList("lib/armeabi-v7a/libliapp.so"))
                .protections.contains("LIAPP"));
        assertTrue(ApkProtectionDetector.detectFromEntryPaths(Collections.singletonList("assets/appguard/config"))
                .protections.contains("AppGuard"));
        assertTrue(ApkProtectionDetector.detectFromEntryPaths(Collections.singletonList("lib/arm64-v8a/libkwscmm.so"))
                .protections.contains("KiwiSec"));
        assertTrue(ApkProtectionDetector.detectFromEntryPaths(Collections.singletonList("lib/armeabi-v7a/libapkprotect2.so"))
                .protections.contains("APKProtect"));
        assertTrue(ApkProtectionDetector.detectFromEntryPaths(Collections.singletonList("lib/arm64-v8a/libpairipx.so"))
                .protections.contains("Google加固 (PairIP)"));
        assertTrue(ApkProtectionDetector.detectFromEntryPaths(Collections.singletonList("assets/mixz.dex"))
                .protections.contains("Tencent Legu"));
    }
}
