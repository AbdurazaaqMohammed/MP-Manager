package io.github.abdurazaaqmohammed.ui.editor;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SystemWriteGuardTest {

    @Test
    public void classifiesCriticalSystemPartitionsAndFiles() {
        assertEquals(SystemWriteGuard.RiskReason.SYSTEM_ROOT, SystemWriteGuard.classifyPath("/"));
        assertEquals(SystemWriteGuard.RiskReason.CRITICAL_PARTITION,
                SystemWriteGuard.classifyPath("/system/build.prop"));
        assertEquals(SystemWriteGuard.RiskReason.CRITICAL_PARTITION,
                SystemWriteGuard.classifyPath("/vendor/etc/fstab.qcom"));
        assertEquals(SystemWriteGuard.RiskReason.CRITICAL_PARTITION,
                SystemWriteGuard.classifyPath("/product/overlay/test.apk"));
        assertEquals(SystemWriteGuard.RiskReason.CRITICAL_PARTITION,
                SystemWriteGuard.classifyPath("/data/adb/modules/demo/module.prop"));
        assertEquals(SystemWriteGuard.RiskReason.CRITICAL_PARTITION,
                SystemWriteGuard.classifyPath("/data/system/packages.xml"));
        assertTrue(SystemWriteGuard.isProtectedSystemPath("/system_ext/etc/init/demo.rc"));
    }

    @Test
    public void classifiesRawBlockDevicesBootImagesAndTraversal() {
        assertEquals(SystemWriteGuard.RiskReason.RAW_BLOCK_DEVICE,
                SystemWriteGuard.classifyPath("/dev/block/by-name/boot_a"));
        assertEquals(SystemWriteGuard.RiskReason.BOOT_FIRMWARE_IMAGE,
                SystemWriteGuard.classifyPath("/sdcard/Download/init_boot_patched.img"));
        assertEquals(SystemWriteGuard.RiskReason.BOOT_FIRMWARE_IMAGE,
                SystemWriteGuard.classifyPath("/data/local/tmp/vbmeta.img"));
        assertEquals(SystemWriteGuard.RiskReason.PATH_TRAVERSAL,
                SystemWriteGuard.classifyPath("/data/local/tmp/../../system/build.prop"));
        assertTrue(SystemWriteGuard.isProtectedSystemPath("/dev/block/sda1"));
    }

    @Test
    public void allowsNormalUserAndAppPaths() {
        assertEquals(SystemWriteGuard.RiskReason.SAFE,
                SystemWriteGuard.classifyPath("/sdcard/Documents/notes.txt"));
        assertEquals(SystemWriteGuard.RiskReason.SAFE,
                SystemWriteGuard.classifyPath("/storage/emulated/0/Download/config.json"));
        assertEquals(SystemWriteGuard.RiskReason.SAFE,
                SystemWriteGuard.classifyPath("/data/local/tmp/test.sh"));
        assertFalse(SystemWriteGuard.isProtectedSystemPath(""));
        assertFalse(SystemWriteGuard.isProtectedSystemPath(null));
    }
}
