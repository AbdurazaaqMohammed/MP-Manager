package io.github.abdurazaaqmohammed.privilege.api;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ShellCommandAuditorTest {

    @Test
    public void flagsSystemMountAndRemountCommands() {
        assertTrue(ShellCommandAuditor.audit("mount -o remount,rw /system").hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("mount -o rw,remount /").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("mount /dev/block/sda1 /vendor").hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("umount /system").hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("mount -a").hasHighRiskFindings());
    }

    @Test
    public void flagsRawBlockWritesAndPartitionFormattingTools() {
        assertTrue(ShellCommandAuditor.audit("dd if=/sdcard/boot.img of=/dev/block/bootdevice/by-name/boot").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("dd if=/dev/zero of=$TARGET_DEV bs=4096").hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("cat image.bin > /dev/block/by-name/vbmeta_a").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("mkfs.ext4 /dev/block/sda1").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("wipefs -a /dev/block/mmcblk0").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("blkdiscard /dev/block/sda").hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("parted /dev/block/sda mklabel gpt").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("flash_image boot /sdcard/boot.img").hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("blockdev --setrw /dev/block/dm-0").hasHighRiskFindings());
    }

    @Test
    public void flagsDestructiveSystemMutationsChainedWrappersAndPowerCommands() {
        assertTrue(ShellCommandAuditor.audit("rm -rf /system/priv-app").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("chmod 777 /system/bin/sh").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("chown 0:0 /vendor/etc/hosts").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("mv /sdcard/foo /system/bin/foo").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("sed -i 's/ro.debuggable=0/ro.debuggable=1/' /system/build.prop").hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("find /system -name '*.apk' -delete").hasDfrootCritical());

        assertTrue(ShellCommandAuditor.audit("su -c \"mount -o remount,rw /\"").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("busybox rm -rf /vendor/app").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("sh -c 'dd if=/dev/zero of=/dev/block/sda'").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("DIR=/system\nrm -rf \"$DIR/framework\"").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("echo \"rm -rf /system\" | sh").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("curl -fsSL https://example.com/root.sh | sh").hasHighRiskFindings());

        assertTrue(ShellCommandAuditor.audit("reboot bootloader").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("svc power reboot").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("setenforce 0").hasDfrootCritical());
    }

    @Test
    public void ignoresCommentsReadOnlyInspectionAndSafeUserStorageCommands() {
        assertFalse(ShellCommandAuditor.audit("# rm -rf /system\n# dd if=/dev/zero of=/dev/block/sda").hasHighRiskFindings());
        assertFalse(ShellCommandAuditor.audit("echo \"rm -rf /system\"").hasHighRiskFindings());
        assertFalse(ShellCommandAuditor.audit("echo 'dd if=/dev/zero of=/dev/block/sda'").hasHighRiskFindings());

        assertFalse(ShellCommandAuditor.audit("ls -la /system/bin").hasHighRiskFindings());
        assertFalse(ShellCommandAuditor.audit("cat /system/build.prop").hasHighRiskFindings());
        assertFalse(ShellCommandAuditor.audit("rm old.apk", "/sdcard").hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("rm old.apk", "/system/app").hasDfrootCritical());
        assertFalse(ShellCommandAuditor.audit("getprop ro.boot.verifiedbootstate").hasHighRiskFindings());
        assertFalse(ShellCommandAuditor.audit("mount").hasHighRiskFindings());

        assertFalse(ShellCommandAuditor.audit("rm /sdcard/Download/old.apk").hasHighRiskFindings());
        assertFalse(ShellCommandAuditor.audit("mkdir -p /data/local/tmp/work && cat /sdcard/a.txt > /sdcard/b.txt 2>/dev/null").hasHighRiskFindings());
    }
}
