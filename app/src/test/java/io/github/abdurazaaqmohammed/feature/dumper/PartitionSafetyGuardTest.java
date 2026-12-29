package io.github.abdurazaaqmohammed.feature.dumper;
import io.github.abdurazaaqmohammed.ui.dumper.PartitionSafetyGuard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class PartitionSafetyGuardTest {

    @Test
    public void flagsRawBlockDevicesAndCriticalPartitionsOnFlash() {
        PartitionSafetyGuard.PartitionRisk risk = PartitionSafetyGuard.assessPartitionFlash(
                Arrays.asList("/dev/block/bootdevice/by-name/boot_a", "/dev/block/by-name/vbmeta_a"),
                "/sdcard/Download/boot_a.img");
        assertTrue(risk.requiresCountdown);
        assertTrue(risk.criticalPartition);
        assertTrue(risk.targets.contains("/dev/block/bootdevice/by-name/boot_a"));
        assertTrue(risk.targets.contains("/sdcard/Download/boot_a.img"));

        assertTrue(PartitionSafetyGuard.isBlockDevicePath("/dev/block/sda1"));
        assertTrue(PartitionSafetyGuard.isBlockDevicePath("/dev/mmcblk0p2"));
        assertTrue(PartitionSafetyGuard.isCriticalPartitionPath("/dev/block/by-name/init_boot_b"));
        assertTrue(PartitionSafetyGuard.isCriticalBootImagePath("/sdcard/vbmeta.img"));
    }

    @Test
    public void guardsBlockAndSystemMountsWhileAllowingRegularUserImages() {
        PartitionSafetyGuard.PartitionRisk blockMount =
                PartitionSafetyGuard.assessImageMount("/dev/block/dm-0");
        assertTrue(blockMount.requiresCountdown);
        assertTrue(blockMount.criticalPartition);

        PartitionSafetyGuard.PartitionRisk systemImgMount =
                PartitionSafetyGuard.assessImageMount("/system/etc/system.img");
        assertTrue(systemImgMount.requiresCountdown);

        PartitionSafetyGuard.PartitionRisk bootImgMount =
                PartitionSafetyGuard.assessImageMount("/sdcard/Download/vendor_boot.img");
        assertTrue(bootImgMount.requiresCountdown);

        PartitionSafetyGuard.PartitionRisk userRomMount =
                PartitionSafetyGuard.assessImageMount("/sdcard/Download/lineage-rootfs.img");
        assertFalse(userRomMount.requiresCountdown);

        PartitionSafetyGuard.PartitionRisk tempImgMount =
                PartitionSafetyGuard.assessImageMount("/data/local/tmp/userdata_test.img");
        assertFalse(tempImgMount.requiresCountdown);

        PartitionSafetyGuard.PartitionRisk empty =
                PartitionSafetyGuard.assessImageMount("");
        assertFalse(empty.requiresCountdown);

        PartitionSafetyGuard.PartitionRisk singleTargetFlash = PartitionSafetyGuard.assessPartitionFlash(
                Collections.singletonList("/dev/block/by-name/super"), null);
        assertTrue(singleTargetFlash.requiresCountdown);
        assertTrue(singleTargetFlash.criticalPartition);
    }
}
