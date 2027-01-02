package io.github.abdurazaaqmohammed.domain.apk.extract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import io.github.abdu.domain.apk.extract.InstallPackageInfo;

public class InstallPackageInfoTest {

    @Test
    public void file_constructor_defaults() {
        File f = new File("/tmp/opencode/store/app.apk");
        InstallPackageInfo info = new InstallPackageInfo(f, InstallPackageInfo.Format.APK);
        assertSame(f, info.file);
        assertEquals("app.apk", info.name);
        assertEquals(InstallPackageInfo.Format.APK, info.format);
        assertEquals("APK", info.formatLabel());
        assertNull(info.packageName);
        assertNull(info.versionName);
        assertEquals(-1, info.minSdk);
        assertTrue(!info.enabled && info.versionCode == 0L);
    }

    @Test
    public void snapshot_and_convenience_constructors() {
        InstallPackageInfo snap = new InstallPackageInfo("com.example", "1.2", 12,
                100L, 200L, true, new String[]{"a", "b"}, 34, 21, "/data", 1,
                "name.apk", InstallPackageInfo.Format.SPLIT_APK);
        assertNull(snap.file);
        assertEquals("", snap.path);
        assertEquals("com.example", snap.packageName);
        assertEquals("1.2", snap.versionName);
        assertEquals(12L, snap.versionCode);
        assertTrue(snap.enabled);
        assertEquals(34, snap.targetSdk);
        assertEquals(21, snap.minSdk);
        assertEquals("SPLIT_APK", snap.formatLabel());
        InstallPackageInfo bare = new InstallPackageInfo("p");
        assertEquals("", bare.name);
        assertEquals("", bare.formatLabel());
    }
}