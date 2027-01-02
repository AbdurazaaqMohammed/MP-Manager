package io.github.abdu.privilege.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import io.github.abdu.privilege.api.DeadManProtectionManager;
import io.github.abdu.privilege.api.SafetyPathResolver;

public class DeadManProtectionManagerTest {

    @org.junit.Test
    public void aliasesAndNewEntriesUnderAliasedParentsRequireConfirmation() {
        DeadManProtectionManager.RiskReport report = DeadManProtectionManager.assessFileOperation(
                DeadManProtectionManager.OperationType.WRITE_OR_MODIFY,
                java.util.List.of("/data/local/tmp/adb-link/service.d/newscript"), true,
                path -> path.replace("/data/local/tmp/adb-link", "/data/adb"));
        assertTrue(report.requiresConfirmation);
        assertTrue(report.dfrootCritical);
        assertTrue(report.targets.contains("/data/adb/service.d/newscript"));
        assertTrue(DeadManProtectionManager.assessFileOperation(
                DeadManProtectionManager.OperationType.DELETE, java.util.List.of("/system/app"), true,
                path -> "C:/system").dfrootCritical);
        assertTrue(DeadManProtectionManager.assessFileOperation(
                DeadManProtectionManager.OperationType.WRITE_OR_MODIFY, java.util.List.of("/sdcard/unknown"), true,
                path -> { throw new java.io.IOException("Cannot resolve"); }).requiresConfirmation);
    }

    @Test
    public void resolvesOriginalSymlinkOperandBeforeParentTraversal() {
        String original = "/data/local/tmp/pivot/../dm-0";
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        SafetyPathResolver.Resolver resolver = path -> {
            assertEquals(original, path);
            calls.incrementAndGet();
            return "/dev/block/dm-0";
        };
        assertEquals(DeadManProtectionManager.Zone.BLOCK_DEVICE,
                DeadManProtectionManager.classifyZone(original, resolver));
        DeadManProtectionManager.RiskReport report = DeadManProtectionManager.assessFileOperation(
                DeadManProtectionManager.OperationType.WRITE_OR_MODIFY, java.util.List.of(original), true, resolver);
        assertTrue(report.requiresConfirmation);
        assertTrue(report.dfrootCritical);
        assertTrue(report.targets.contains("/dev/block/dm-0"));
        assertEquals(2, calls.get());
        assertEquals(DeadManProtectionManager.Zone.SYSTEM, DeadManProtectionManager.classifyZone(
                "/system/pivot/../bin", path -> "/sdcard/safe"));
    }

    @Test
    public void classifiesProtectedSystemPartitionsBootImagesAndBlockDevices() {
        assertTrue(DeadManProtectionManager.isProtectedPath("/"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/system"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/system/build.prop"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/vendor/etc/fstab.qcom"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/product/app/Test.apk"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/system_ext/priv-app"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/odm"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/apex"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/boot"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/data/adb/ksu/bin"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/data/system/packages.xml"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/init"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/default.prop"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/fstab.default"));

        assertEquals(DeadManProtectionManager.Zone.BLOCK_DEVICE,
                DeadManProtectionManager.classifyZone("/dev/block/bootdevice/by-name/boot_a"));
        assertTrue(DeadManProtectionManager.isProtectedPath("/dev/block/sda1"));
        assertTrue(DeadManProtectionManager.isCriticalBlockOrBoot("/dev/mmcblk0p1"));
        assertTrue(DeadManProtectionManager.isCriticalBootImage("/boot/boot_a.img"));
        assertTrue(DeadManProtectionManager.isCriticalBootImage("/vendor/etc/init_boot.img"));
        assertFalse(DeadManProtectionManager.isCriticalBlockOrBoot("/sdcard/Download/boot_a.img"));
        assertFalse(DeadManProtectionManager.isCriticalBootImage("/sdcard/init_boot.img"));
        assertFalse(DeadManProtectionManager.isCriticalBootImage("/sdcard/vbmeta_system.img"));

        // Path traversal escape out of /sdcard into /system is still treated as protected.
        assertTrue(DeadManProtectionManager.isProtectedPath("/sdcard/Download/../../../system/build.prop"));
    }

    @Test
    public void allowsNormalUserStorageAndHarmlessPaths() {
        assertEquals(DeadManProtectionManager.Zone.USER_STORAGE,
                DeadManProtectionManager.classifyZone("/sdcard/Download/photo.jpg"));
        assertFalse(DeadManProtectionManager.isProtectedPath("/sdcard/Download/photo.jpg"));
        assertFalse(DeadManProtectionManager.isProtectedPath("/storage/emulated/0/Documents/notes.txt"));
        assertFalse(DeadManProtectionManager.isProtectedPath("/data/local/tmp/test.txt"));
        assertFalse(DeadManProtectionManager.isProtectedPath("/dev/null"));
    }

    @Test
    public void assessesFileOperationRiskAndCountdownCorrectly() {
        DeadManProtectionManager.RiskReport systemDelete = DeadManProtectionManager.assessFileOperation(
                DeadManProtectionManager.OperationType.DELETE,
                "/system/priv-app/SystemUI/SystemUI.apk", true);
        assertTrue(systemDelete.requiresConfirmation);
        assertTrue(systemDelete.dfrootCritical);
        assertEquals(5, systemDelete.countdownSeconds);

        DeadManProtectionManager.RiskReport flashOp = DeadManProtectionManager.assessFileOperation(
                DeadManProtectionManager.OperationType.FLASH_PARTITION,
                Collections.singletonList("/dev/block/by-name/boot"), true);
        assertTrue(flashOp.requiresConfirmation);
        assertTrue(flashOp.dfrootCritical);
        assertEquals(5, flashOp.countdownSeconds);

        DeadManProtectionManager.RiskReport storageRootWipe = DeadManProtectionManager.assessFileOperation(
                DeadManProtectionManager.OperationType.DELETE,
                Arrays.asList("/sdcard/DCIM", "/sdcard/Download/small.txt"), false);
        assertTrue(storageRootWipe.requiresConfirmation);

        DeadManProtectionManager.RiskReport normalDelete = DeadManProtectionManager.assessFileOperation(
                DeadManProtectionManager.OperationType.DELETE,
                "/sdcard/Download/temp.txt", false);
        assertFalse(normalDelete.requiresConfirmation);
        assertEquals(0, normalDelete.countdownSeconds);
    }

    @Test
    public void detectsDfrootLockedBootloaderWithActiveRoot() {
        DeadManProtectionManager.EnvironmentState dfroot = DeadManProtectionManager.inspectEnvironment(
                key -> switch (key) {
                    case "ro.boot.verifiedbootstate" -> "green";
                    case "ro.boot.flash.locked" -> "1";
                    default -> "";
                },
                "/data/adb/ksu"::equals);
        assertTrue(dfroot.rootDetected);
        assertTrue(dfroot.kernelSuDetected);
        assertTrue(dfroot.bootloaderLocked);
        assertTrue(dfroot.dfrootAtRisk);

        DeadManProtectionManager.EnvironmentState unlockedMagisk = DeadManProtectionManager.inspectEnvironment(
                key -> switch (key) {
                    case "ro.boot.verifiedbootstate" -> "orange";
                    case "ro.boot.flash.locked" -> "0";
                    default -> "";
                },
                "/data/adb/magisk"::equals);
        assertTrue(unlockedMagisk.rootDetected);
        assertTrue(unlockedMagisk.magiskDetected);
        assertFalse(unlockedMagisk.bootloaderLocked);
        assertFalse(unlockedMagisk.dfrootAtRisk);

        DeadManProtectionManager.EnvironmentState stockUnrooted = DeadManProtectionManager.inspectEnvironment(
                key -> "green",
                path -> false);
        assertFalse(stockUnrooted.rootDetected);
        assertFalse(stockUnrooted.dfrootAtRisk);
    }

    @Test
    public void exposesProtectedRulesSummary() {
        assertFalse(DeadManProtectionManager.getProtectedRulesSummary().isEmpty());
    }
}
