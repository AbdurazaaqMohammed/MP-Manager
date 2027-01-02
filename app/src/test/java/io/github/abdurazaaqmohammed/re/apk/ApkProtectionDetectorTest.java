package io.github.abdurazaaqmohammed.re.apk;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.re.apk.ApkProtectionDetector;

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
    public void doesNotFlagInnocuousNamesContainingNewSignatures() {
        // Ordinary asset/library names that merely contain a new packer
        // substring inside a longer word must not be labelled as protected.
        ApkProtectionDetector.Result result = ApkProtectionDetector.detectFromEntryPaths(Arrays.asList(
                "assets/kiwi_fruit.png",
                "assets/liappreciation.jpg",
                "assets/appguardian_notes.txt",
                "lib/arm64-v8a/libshield.so.bak",
                "assets/shield_config_notes.txt",
                "assets/appsealingguide.txt",
                "assets/mix.dex.bak",
                "assets/mixz.dex.old",
                "lib/arm64-v8a/libliapp.so.bak",
                "lib/arm64-v8a/libkwscmm.so.txt",
                "assets/dex_cache_notes.txt",
                "assets/ijiami.dat.bak",
                "lib/arm64-v8a/libijmdataencryption.so.bak",
                "assets/pairipx.png"
        ));
        assertFalse(result.protections.toString(), result.isProtected);
        assertEquals(Collections.emptyList(), result.protections);
    }

    @Test
    public void stillDetectsAnchoredNewSignatures() {
        ApkProtectionDetector.Result result = ApkProtectionDetector.detectFromEntryPaths(Arrays.asList(
                "lib/arm64-v8a/libpairipx.so",
                "lib/arm64-v8a/libsecpreload.so",
                "lib/arm64-v8a/libijmdataencryption.so",
                "assets/mixz.dex",
                "assets/dex_cache/secdata0.dat",
                "assets/ijiami.ajm",
                "assets/dp.x86",
                "assets/liapp/loader.dat",
                "assets/appguard.dat",
                "assets/kiwi/config.json",
                "assets/shield_config.json",
                "assets/appsealing/init.dat"
        ));
        assertTrue(result.protections.contains("Google加固 (PairIP)"));
        assertTrue(result.protections.contains("Bangcle / SecNeo"));
        assertTrue(result.protections.contains("Ijiami"));
        assertTrue(result.protections.contains("Tencent Legu"));
        assertTrue(result.protections.contains("DexProtector"));
        assertTrue(result.protections.contains("LIAPP"));
        assertTrue(result.protections.contains("AppGuard"));
        assertTrue(result.protections.contains("KiwiSec"));
        assertTrue(result.protections.contains("Promon SHIELD"));
        assertTrue(result.protections.contains("AppSealing"));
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
