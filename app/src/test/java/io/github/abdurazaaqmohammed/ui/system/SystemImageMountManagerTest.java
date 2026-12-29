package io.github.abdurazaaqmohammed.ui.system;
import io.github.abdurazaaqmohammed.ui.system.SystemImageMountManager;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdurazaaqmohammed.ui.dumper.PartitionSafetyGuard;
import io.github.abdurazaaqmohammed.privilege.api.ShellCommandAuditor;

public class SystemImageMountManagerTest {
    @Test
    public void protectedPrimaryAndFallbackMountsStayReadOnlyAndRequireApproval() {
        for (String source : new String[]{"/dev/block/dm-0", "/system/images/system.img"}) {
            String primary = SystemImageMountManager.buildMountCommand(source, "/data/local/tmp/browse", "-t ext4 ",
                    source.startsWith("/dev/block/"));
            String fallback = SystemImageMountManager.buildFallbackMountCommand(source, "/data/local/tmp/browse");
            assertTrue(primary, primary.contains(source.startsWith("/dev/block/") ? "mount -o ro -t ext4 " : "mount -o ro,loop -t ext4 "));
            assertTrue(fallback, fallback.startsWith("mount -o ro,loop "));
            // ro does not suppress ext4 journal replay, so both paths still need the gate.
            assertTrue(PartitionSafetyGuard.assessImageMount(source).requiresCountdown);
            assertTrue(ShellCommandAuditor.audit(primary, "/").hasHighRiskFindings());
            assertTrue(ShellCommandAuditor.audit(fallback, "/").hasHighRiskFindings());
        }
    }
}
