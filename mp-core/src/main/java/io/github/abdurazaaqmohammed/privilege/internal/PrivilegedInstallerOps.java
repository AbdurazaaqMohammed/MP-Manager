package io.github.abdurazaaqmohammed.privilege.internal;

import android.os.Build;

import io.github.abdurazaaqmohammed.util.text.PackageGuards;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/** Pure command-building helpers for the privileged install flow. */
final class PrivilegedInstallerOps {

    // PackageManagerHidden INSTALL_* values (InstallerX hidden-api module).
    static final int FLAG_REPLACE_EXISTING = 0x00000002;
    static final int FLAG_ALLOW_TEST = 0x00000004;
    static final int FLAG_REQUEST_DOWNGRADE = 0x00000080;
    static final int FLAG_BYPASS_LOW_TARGET = 0x01000000;

    private PrivilegedInstallerOps() {
    }

    // ---- root transport (extends RootManager pm flow with spoof) ----

    public static String buildCreateCommand(long totalSize, String installerPkg, int flags) {
        StringBuilder sb = new StringBuilder("pm install-create -r");
        if ((flags & FLAG_ALLOW_TEST) != 0) sb.append(" -t");
        if ((flags & FLAG_REQUEST_DOWNGRADE) != 0) sb.append(" -d");
        if ((flags & FLAG_BYPASS_LOW_TARGET) != 0
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            sb.append(" --bypass-low-target-sdk-block");
        }
        if (installerPkg != null && PackageGuards.isPackageNameValid(installerPkg)) {
            sb.append(" -i ").append(ShellQuote.escapeShellArg(installerPkg));
        }
        // Sessions default to installLocation INTERNAL_ONLY, which makes
        // PackageManager reject the create at once with "Requested internal
        // only, but not enough space" when its conservative free-space
        // estimate (which excludes cache-clearable and low-disk-reserve
        // bytes) does not fit the -S size, even though the install would
        // succeed. Auto location plus no upfront size defers the real check
        // to commit time, where the system allocates with the actual install
        // size and can free cached data — matching how other installers and
        // Play behave.
        sb.append(" --install-location 0");
        return sb.toString();
    }

    /**
     * Some ROMs ship an older {@code pm} that rejects a switch we passed
     * (e.g. {@code --bypass-low-target-sdk-block} pre-Android 14). If the
     * failure is an unknown option, return the command minus that option so
     * the caller can retry; otherwise return null. The installer flag
     * ({@code -i}, supported since the earliest session installs) is dropped
     * last, so attribution is preserved whenever the ROM allows it.
     */
    public static String downgradeCreateCommand(String cmd, String combinedOutput) {
        if (cmd == null || combinedOutput == null
                || !combinedOutput.contains("Unknown option")) return null;
        if (cmd.contains(" --bypass-low-target-sdk-block")) {
            return cmd.replace(" --bypass-low-target-sdk-block", "");
        }
        int i = cmd.indexOf(" -i ");
        if (i >= 0) {
            int s = cmd.indexOf(" -S ", i);
            if (s > i) return cmd.substring(0, i) + cmd.substring(s);
            return cmd.substring(0, i);
        }
        return null;
    }

    public static String combinedOutput(String out, String err) {
        String a = out == null ? "" : out;
        String b = err == null ? "" : err;
        return a + "\n" + b;
    }

    public static String stripInstallerFlag(String cmd) {
        if (cmd == null) return null;
        int i = cmd.indexOf(" -i ");
        if (i < 0) return null;
        int s = cmd.indexOf(" -S ", i);
        if (s > i) return cmd.substring(0, i) + cmd.substring(s);
        return cmd.substring(0, i);
    }
}