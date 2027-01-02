package io.github.abdu.privilege.internal;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.privilege.internal.ShizukuFile;

/** Checks when Android/data needs an elevated backend. */
public class AndroidDataAccessPolicyTest {

    @Test
    public void android10WithLegacyStorageAllowsDirectAccess() {
        assertFalse(ShizukuFile.isAndroidDataRestrictedFor(29, true));
    }

    @Test
    public void android10WithoutLegacyStorageNeedsElevation() {
        assertTrue(ShizukuFile.isAndroidDataRestrictedFor(29, false));
    }

    @Test
    public void android11AndNewerNeedElevation() {
        assertTrue(ShizukuFile.isAndroidDataRestrictedFor(30, true));
        assertTrue(ShizukuFile.isAndroidDataRestrictedFor(33, true));
    }

    @Test
    public void olderVersionsAllowDirectAccess() {
        assertFalse(ShizukuFile.isAndroidDataRestrictedFor(28, false));
        assertFalse(ShizukuFile.isAndroidDataRestrictedFor(23, false));
    }

    @Test
    public void androidDataPathsAreDetected() {
        assertTrue(ShizukuFile.isAndroidDataPath("/storage/emulated/0/Android/data/com.example/files/a.txt"));
        assertTrue(ShizukuFile.isAndroidDataPath("/sdcard/Android/data/com.example"));
        assertTrue(ShizukuFile.isAndroidDataPath("/storage/emulated/0/Android/obb/com.example/a.obb"));
        assertFalse(ShizukuFile.isAndroidDataPath("/storage/emulated/0/Download/a.txt"));
    }
}
