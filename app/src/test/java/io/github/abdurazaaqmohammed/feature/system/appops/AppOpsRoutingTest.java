package io.github.abdurazaaqmohammed.feature.system.appops;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * JVM coverage of AppOps elevated routing: routing matches the privilege
 * kind a command needs against the capability each channel holds, not a
 * fixed priority order. Shell commands (cmd, pm, dumpsys, am) need a shell
 * or root uid, so Dhizuku — whose process runs with an app uid — is never
 * selected while Root or Shizuku is available; only with neither present
 * is Dhizuku a last resort. Root beats Shizuku deterministically when both
 * qualify. NONE leaves a reason when the kind is unavailable everywhere.
 */
public class AppOpsRoutingTest {

    private static AppOpsEngine.ElevatedChannel resolve(
            boolean rootEnabled, boolean rootAvailable,
            boolean dhizukuEnabled, boolean dhizukuGranted,
            boolean shizukuEnabled, boolean shizukuReady) {
        StringBuilder reason = new StringBuilder();
        return AppOpsEngine.resolveElevatedChannel(
                AppOpsEngine.CommandKind.SHELL,
                rootEnabled, rootAvailable,
                dhizukuEnabled, dhizukuGranted,
                shizukuEnabled, shizukuReady, reason);
    }

    private static AppOpsEngine.ElevatedChannel resolveRootOnly(
            boolean rootEnabled, boolean rootAvailable,
            boolean dhizukuEnabled, boolean dhizukuGranted,
            boolean shizukuEnabled, boolean shizukuReady) {
        StringBuilder reason = new StringBuilder();
        return AppOpsEngine.resolveElevatedChannel(
                AppOpsEngine.CommandKind.ROOT_ONLY,
                rootEnabled, rootAvailable,
                dhizukuEnabled, dhizukuGranted,
                shizukuEnabled, shizukuReady, reason);
    }

    @Test
    public void rootWinsWhenAvailableForShellCommands() {
        assertEquals(AppOpsEngine.ElevatedChannel.ROOT,
                resolve(true, true, true, true, true, true));
        assertEquals(AppOpsEngine.ElevatedChannel.ROOT,
                resolve(true, true, false, false, false, false));
    }

    @Test
    public void shizukuBeatsDhizukuForShellCommands() {
        // The user's case: no root, Dhizuku enabled+granted, Shizuku
        // available — the shell command must go to Shizuku, not Dhizuku.
        assertEquals(AppOpsEngine.ElevatedChannel.SHIZUKU,
                resolve(false, false, true, true, true, true));
        // Dhizuku disabled changes nothing for shell commands.
        assertEquals(AppOpsEngine.ElevatedChannel.SHIZUKU,
                resolve(false, false, false, false, true, true));
    }

    @Test
    public void dhizukuIsShellLastResortWithReason() {
        StringBuilder reason = new StringBuilder();
        assertEquals(AppOpsEngine.ElevatedChannel.DHIZUKU,
                AppOpsEngine.resolveElevatedChannel(
                        AppOpsEngine.CommandKind.SHELL,
                        false, false, true, true, false, false, reason));
        assertTrue(reason.length() > 0);
        assertTrue(reason.toString().contains("Dhizuku"));
    }

    @Test
    public void rootOnlyCommandsNeverUseShizukuOrDhizuku() {
        assertEquals(AppOpsEngine.ElevatedChannel.ROOT,
                resolveRootOnly(true, true, true, true, true, true));
        assertEquals(AppOpsEngine.ElevatedChannel.NONE,
                resolveRootOnly(false, false, true, true, true, true));
    }

    @Test
    public void noneForShellWhenNoCapableChannelAndReasonExplains() {
        StringBuilder reason = new StringBuilder();
        assertEquals(AppOpsEngine.ElevatedChannel.NONE,
                AppOpsEngine.resolveElevatedChannel(
                        AppOpsEngine.CommandKind.SHELL,
                        false, false, false, false, false, false, reason));
        assertTrue(reason.toString().contains("root or Shizuku"));
    }

    @Test
    public void enabledButUnavailableRootYieldsToShizuku() {
        assertEquals(AppOpsEngine.ElevatedChannel.SHIZUKU,
                resolve(true, false, true, true, true, true));
        assertEquals(AppOpsEngine.ElevatedChannel.SHIZUKU,
                resolve(true, false, false, false, true, true));
    }

    @Test
    public void availableButDisabledChannelsNeverWin() {
        // Availability without the user's channel switch on is not routing.
        assertEquals(AppOpsEngine.ElevatedChannel.SHIZUKU,
                resolve(false, true, true, true, true, true));
        assertEquals(AppOpsEngine.ElevatedChannel.NONE,
                resolveRootOnly(false, true, true, true, true, true));
    }

    @Test
    public void channelSupportsKindMirrorsResolve() {
        assertTrue(AppOpsEngine.channelSupportsKind(
                AppOpsEngine.CommandKind.SHELL,
                false, false, true, true, true, true));
        assertFalse(AppOpsEngine.channelSupportsKind(
                AppOpsEngine.CommandKind.ROOT_ONLY,
                false, false, true, true, true, true));
        assertFalse(AppOpsEngine.channelSupportsKind(
                AppOpsEngine.CommandKind.SHELL,
                false, false, false, false, false, false));
    }
}
