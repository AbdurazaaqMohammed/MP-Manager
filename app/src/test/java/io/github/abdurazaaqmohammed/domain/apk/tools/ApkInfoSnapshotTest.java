package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.tools.ApkInfoSnapshot;
import io.github.abdu.domain.apk.tools.ApkInfoSnapshot;
import io.github.abdu.domain.apk.tools.ApkInfoSnapshot;
import io.github.abdu.domain.apk.tools.ApkInfoSnapshot;
import io.github.abdu.domain.apk.tools.ApkInfoSnapshot;
import io.github.abdu.domain.apk.tools.ApkInfoSnapshot;
import io.github.abdu.domain.apk.tools.ApkInfoSnapshot;
import io.github.abdu.domain.apk.tools.ApkInfoSnapshot;

public class ApkInfoSnapshotTest {

    @Test
    public void null_defaults() {
        ApkInfoSnapshot bare = new ApkInfoSnapshot(null, null, null, 0L, 0, 0, 0,
                null, null, false, false, null, false, false, false, false, false, false, 0L);
        assertEquals("", bare.packageName());
        assertEquals("", bare.label());
        assertEquals("", bare.versionName());
        assertEquals("", bare.signatureLabel());
        assertEquals("", bare.certSha256());
        assertEquals(false, bare.signatureAnalyzed());
        assertEquals(false, bare.protectedApk());
        assertEquals(false, bare.complete());
    }

    @Test
    public void roundtrip_accessors() {
        ApkInfoSnapshot s = new ApkInfoSnapshot("com.a", "App", "2.0", 120L, 33, 24, 900,
                "verified", "cafe", true, true, "packed", true, true, true, true, true, true, 555L);
        assertEquals("com.a", s.packageName());
        assertEquals("App", s.label());
        assertEquals("2.0", s.versionName());
        assertEquals(120L, s.versionCode());
        assertEquals(33, s.targetSdk());
        assertEquals(24, s.minSdk());
        assertEquals(900, s.entryCount());
        assertEquals("verified", s.signatureLabel());
        assertEquals("cafe", s.certSha256());
        assertEquals(true, s.signatureAnalyzed());
        assertEquals(true, s.protectedApk());
        assertEquals("packed", s.protectionSummary());
        assertEquals(true, s.protectionAnalyzed());
        assertEquals(true, s.hasIl2Cpp());
        assertEquals(true, s.hasNativeLibs());
        assertEquals(true, s.isFlutter());
        assertEquals(true, s.nativeAnalyzed());
        assertEquals(true, s.complete());
        assertEquals(555L, s.storedAt());
    }
}
