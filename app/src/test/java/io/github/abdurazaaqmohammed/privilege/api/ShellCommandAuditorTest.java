package io.github.abdurazaaqmohammed.privilege.api;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.privilege.api.ShellCommandAuditor;

public class ShellCommandAuditorTest {

    @Test
    public void readsFlaggedSourcedAndDirectScriptsRelativeToExecutionCwd() {
        for (String command : new String[]{"sh -x './clean up.sh' argument", "/system/bin/sh -eu -- './clean up.sh'",
                "source './clean up.sh'", ". './clean up.sh'", "'./clean up.sh'", "sh -c \"source './clean up.sh'\""}) {
            ShellCommandAuditor.AuditResult result = ShellCommandAuditor.audit(command, "/system/app", path -> {
                org.junit.Assert.assertEquals("/system/app/clean up.sh", path);
                return "rm -rf old-package";
            });
            assertTrue(command, result.hasDfrootCritical());
        }
        assertFalse(ShellCommandAuditor.audit("sh -x clean.sh", "/sdcard/Download",
                path -> "rm -rf old-package").hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("cd /system/app && sh -x clean.sh", "/sdcard", path -> {
            org.junit.Assert.assertEquals("/system/app/clean.sh", path);
            return "rm old.apk";
        }).hasDfrootCritical());
    }

    @Test
    public void auditsCombinedShellCommandOptions() {
        assertTrue(ShellCommandAuditor.audit("sh -xc 'rm -rf /system'").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("sh -euc 'dd of=/dev/block/dm-0'").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("sh -o xtrace -ec 'rm -rf /vendor'").hasDfrootCritical());
        assertFalse(ShellCommandAuditor.audit("sh -xc 'echo hello'").hasHighRiskFindings());
    }

    @Test
    public void unreadableDynamicAndRecursiveScriptsWarn() {
        assertTrue(ShellCommandAuditor.audit("sh -x unreadable.sh", "/sdcard", path -> null).hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("source missing.sh", "/sdcard", path -> {
            throw new java.io.IOException("Permission denied");
        }).hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("./large.sh", "/sdcard", path -> " ".repeat(262145)).hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("sh \"$SCRIPT\"", "/sdcard", path -> "echo safe").hasHighRiskFindings());
        assertTrue(ShellCommandAuditor.audit("source cycle.sh", "/sdcard", path -> "source cycle.sh").hasHighRiskFindings());
    }

    @Test
    public void resolvesWriteAliasesWithoutDowngradingLexicalProtection() {
        assertTrue(ShellCommandAuditor.audit("dd if=/dev/zero of=/data/local/tmp/block-link", "/sdcard", null,
                path -> path.equals("/data/local/tmp/block-link") ? "/dev/block/dm-0" : path).hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("rm -rf /system/app", "/sdcard", null,
                path -> "C:/system").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("dd of=/sdcard/unknown", "/sdcard", null,
                path -> { throw new java.io.IOException("Cannot resolve"); }).hasHighRiskFindings());
        assertFalse(ShellCommandAuditor.audit("cat /sdcard/unknown", "/sdcard", null,
                path -> { throw new java.io.IOException("Cannot resolve"); }).hasHighRiskFindings());
    }

    @Test
    public void resolvesOriginalSymlinkOperandBeforeParentTraversal() {
        String original = "/data/local/tmp/pivot/../dm-0";
        for (String operand : new String[]{original, "pivot/../dm-0"}) {
            java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
            ShellCommandAuditor.AuditResult audit = ShellCommandAuditor.audit(
                    "dd if=/dev/zero of=" + operand, "/data/local/tmp", null, path -> {
                        org.junit.Assert.assertEquals(original, path);
                        calls.incrementAndGet();
                        return "/dev/block/dm-0";
                    });
            assertTrue(audit.hasDfrootCritical());
            org.junit.Assert.assertEquals(1, calls.get());
        }
        ShellCommandAuditor.AuditResult lexicalBlock = ShellCommandAuditor.audit(
                "dd of=/dev/block/pivot/../dm-0", "/sdcard", null, path -> "/system/file");
        assertTrue(lexicalBlock.hasDfrootCritical());
        assertTrue(lexicalBlock.getDescriptions().toString().contains("raw block device"));
    }

    @Test
    public void readsActualScriptIdentityAfterSymlinkParentTraversal() {
        String canonical = "/data/local/tmp/other/payload.sh";
        for (String cwd : new String[]{"/data/local/tmp", "/system"}) {
            String original = cwd + "/pivot/../payload.sh";
            String lexical = cwd + "/payload.sh";
            for (String operand : new String[]{original, "pivot/../payload.sh"}) {
                for (String prefix : new String[]{"sh ", "source ", ". ", ""}) {
                    String command = prefix + operand;
                    java.util.List<String> reads = new java.util.ArrayList<>();
                    java.util.concurrent.atomic.AtomicInteger scriptResolutions = new java.util.concurrent.atomic.AtomicInteger();
                    ShellCommandAuditor.AuditResult audit = ShellCommandAuditor.audit(command, cwd, path -> {
                        reads.add(path);
                        if (lexical.equals(path)) return "echo safe";
                        if (canonical.equals(path) || original.equals(path)) return "rm -rf /system/app";
                        return null;
                    }, path -> {
                        if ("/system/app".equals(path)) return path;
                        org.junit.Assert.assertEquals(command, original, path);
                        scriptResolutions.incrementAndGet();
                        return canonical;
                    });
                    assertTrue(command, audit.hasDfrootCritical());
                    org.junit.Assert.assertEquals(command, java.util.List.of(canonical), reads);
                    org.junit.Assert.assertEquals(command, 1, scriptResolutions.get());
                }
            }
        }
    }

    @Test
    public void unresolvedScriptIdentityWarnsWithoutReadingLexicalFallback() {
        for (boolean throwsFailure : new boolean[]{false, true}) {
            ShellCommandAuditor.AuditResult audit = ShellCommandAuditor.audit(
                    "sh /system/pivot/../payload.sh", "/data/local/tmp", path -> {
                        org.junit.Assert.fail("Unresolved script identity must not read " + path);
                        return "echo safe";
                    }, path -> {
                        org.junit.Assert.assertEquals("/system/pivot/../payload.sh", path);
                        if (throwsFailure) throw new java.io.IOException("Cannot resolve script identity");
                        return null;
                    });
            assertTrue(audit.hasHighRiskFindings());
            assertFalse(audit.hasDfrootCritical());
        }
    }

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
    public void flagsKernelTracingBpfAndPolicyTampering() {
        assertTrue(ShellCommandAuditor.audit("kexec -e").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("echo c > /proc/sysrq-trigger").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("echo 0 > /sys/fs/selinux/enforce").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("chmod 644 /sys/fs/selinux/booleans").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("echo 1 > /proc/sys/kernel/yama/ptrace_scope").hasDfrootCritical());

        assertTrue(ShellCommandAuditor.audit("strace -p 1234").hasHighRiskFindings());
        assertFalse(ShellCommandAuditor.audit("strace -p 1234").hasDfrootCritical());
        assertTrue(ShellCommandAuditor.audit("bpftool prog load probe.o /sys/fs/bpf/probe").hasHighRiskFindings());

        assertFalse(ShellCommandAuditor.audit("echo c > /sdcard/sysrq-trigger").hasHighRiskFindings());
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
