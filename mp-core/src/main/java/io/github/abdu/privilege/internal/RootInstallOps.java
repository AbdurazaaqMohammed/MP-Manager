package io.github.abdu.privilege.internal;

import io.github.abdu.domain.tools.shell.RootShellRules;
import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.text.PackageGuards;
import io.github.abdu.util.text.ShellQuote;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

// RootManager silent install sessions and their cleanup. Bodies move verbatim from RootManager.
public final class RootInstallOps {

    private RootInstallOps() {
    }

    public static void installSilent(RootManager host, String apkPath) throws IOException {
        installWithInstaller(host, Collections.singletonList(apkPath), null, 0x2);
    }

    /**
     * Session-based silent install that attributes the install to
     * {@code installerPkg} (e.g. Play Store spoof). Runs as uid 0, so
     * PackageManager trusts the {@code -i} installer value the same way
     * InstallerX's binder path trusts its spoofed caller package.
     */
    public static void installWithInstaller(RootManager host, List<String> apkPaths, String installerPkg, int flags) throws IOException {
        if (apkPaths == null || apkPaths.isEmpty()) throw new IOException("No APKs to install");
        if (installerPkg != null && !installerPkg.isEmpty() && !PackageGuards.isPackageNameValid(installerPkg)) {
            throw new IOException("Invalid installer package: " + installerPkg);
        }
        String tag = "_mp" + (System.currentTimeMillis() % 100000);
        StringBuilder copyCmd = new StringBuilder();
        for (int i = 0; i < apkPaths.size(); i++) {
            String tmpPath = "/data/local/tmp/" + tag + "_" + i + ".apk";
            copyCmd.append("cp ").append(ShellQuote.escapeShellArg(apkPaths.get(i))).append(" ").append(ShellQuote.escapeShellArg(tmpPath)).append(" ; ");
        }

        long totalSize = 0;
        for (String p : apkPaths) totalSize += new File(p).length();

        String createCmd = PrivilegedInstallerOps.buildCreateCommand(totalSize, installerPkg, flags);

        ShellResult copyResult = RootExecOps.executeWithInput(host, copyCmd.toString(), null);
        if (!copyResult.isSuccess()) {
            // Remove the partial /data/local/tmp copies before failing.
            cleanupInstallTag(host, tag, apkPaths.size());
            throw new IOException("Failed to copy APKs: " + copyResult.error());
        }

        ShellResult createResult = RootExecOps.execute(host, createCmd);
        for (int attempt = 0; attempt < 2 && !createResult.isSuccess(); attempt++) {
            String retry = PrivilegedInstallerOps.downgradeCreateCommand(createCmd,
                    PrivilegedInstallerOps.combinedOutput(createResult.output(), createResult.error()));
            if (retry == null) break;
            createCmd = retry;
            createResult = RootExecOps.execute(host, createCmd);
        }
        String sessionId = parseSessionId(createResult.output());
        if (!createResult.isSuccess() || sessionId == null) {
            cleanupInstallTag(host, tag, apkPaths.size());
            throw new IOException("Failed to create install session: " + createResult.error() + " " + createResult.output());
        }

        try {
            for (int i = 0; i < apkPaths.size(); i++) {
                String tmpPath = "/data/local/tmp/" + tag + "_" + i + ".apk";
                long size = new File(apkPaths.get(i)).length();
                String writeCmd = "pm install-write -S " + size + " " + sessionId + " split" + i + " " + ShellQuote.escapeShellArg(tmpPath);
                ShellResult writeResult = RootExecOps.execute(host, writeCmd);
                if (!writeResult.isSuccess()) {
                    RootExecOps.execute(host, "pm install-abandon " + sessionId);
                    throw new IOException("Failed to stage split APK " + i + ": " + writeResult.error() + " " + writeResult.output());
                }
            }

            ShellResult commitResult = RootExecOps.execute(host, "pm install-commit " + sessionId);
            String out = commitResult.output() != null ? commitResult.output() : "";
            boolean warnedSuccess = out.contains("Completed with warning") && !out.contains("Failure");
            if (!warnedSuccess && (!commitResult.isSuccess() || (!out.contains("Success") && !out.contains("Session")))) {
                throw new IOException("Install failed: " + commitResult.error() + " " + out);
            }
            host.lastInstallWarning = (warnedSuccess || out.contains("Warning:")) ? out.trim() : "";
        } finally {
            cleanupInstallTag(host, tag, apkPaths.size());
        }
    }

    public static String getLastInstallWarning(RootManager host) {
        return host.lastInstallWarning;
    }

    private static void cleanupInstallTag(RootManager host, String tag, int count) {
        StringBuilder cleanup = new StringBuilder();
        for (int i = 0; i < count; i++) {
            cleanup.append("rm -f ").append(ShellQuote.escapeShellArg("/data/local/tmp/" + tag + "_" + i + ".apk")).append(";");
        }
        cleanup.append("rm -f '/data/local/tmp/_split_").append(0).append(".apk';");
        cleanup.append("rm -f '/data/local/tmp/_install.apk'");
        try {
            RootExecOps.executeWithInput(host, cleanup.toString(), null);
        } catch (Exception ignored) {
        }
    }

    public static String parseSessionId(String output) {
        return RootShellRules.defaultInstance.parseSessionId(output);
    }

    public static void installSplitSilent(RootManager host, List<String> apkPaths) throws IOException {
        installWithInstaller(host, apkPaths, null, 0x2);
    }
}
