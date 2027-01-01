package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeChannelPrefsPort.Channel;
import io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort;
import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession.ShellResult;
import io.github.abdurazaaqmohammed.privilege.internal.PrivilegedInstaller;

import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.privilege.internal.ShellBatchControl;
import io.github.abdurazaaqmohammed.privilege.internal.ShellProcess;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.SharedStorageCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.os.ParcelFileDescriptor;
import androidx.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.LruCache;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.tools.shell.RootPathRules;
import io.github.abdurazaaqmohammed.domain.tools.shell.RootShellRules;

/** W-13 RM chain pass B (R16): silent install sessions extracted from RootManager. Collaborator holds back-ref {@code rm}. Bodies byte-identical modulo rm.-qualification of shell members. */
final class RootInstallOps {
    private final RootManager rm;

    RootInstallOps(RootManager manager) {
        this.rm = manager;
    }

    public void installSilent(String apkPath) throws IOException {
        installWithInstaller(Collections.singletonList(apkPath), null, 0x2);
    }

    /**
     * Session-based silent install that attributes the install to
     * {@code installerPkg} (e.g. Play Store spoof). Runs as uid 0, so
     * PackageManager trusts the {@code -i} installer value the same way
     * InstallerX's binder path trusts its spoofed caller package.
     */
    public void installWithInstaller(List<String> apkPaths, String installerPkg, int flags) throws IOException {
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

        ShellResult copyResult = rm.executeWithInput(copyCmd.toString(), null);
        if (!copyResult.isSuccess()) {
            throw new IOException("Failed to copy APKs: " + copyResult.error());
        }

        ShellResult createResult = rm.execute(createCmd);
        for (int attempt = 0; attempt < 2 && !createResult.isSuccess(); attempt++) {
            String retry = PrivilegedInstallerOps.downgradeCreateCommand(createCmd,
                    PrivilegedInstallerOps.combinedOutput(createResult.output(), createResult.error()));
            if (retry == null) break;
            createCmd = retry;
            createResult = rm.execute(createCmd);
        }
        String sessionId = RootShellRules.defaultInstance.parseSessionId(createResult.output());
        if (!createResult.isSuccess() || sessionId == null) {
            cleanupInstallTag(tag, apkPaths.size());
            throw new IOException("Failed to create install session: " + createResult.error() + " " + createResult.output());
        }

        try {
            for (int i = 0; i < apkPaths.size(); i++) {
                String tmpPath = "/data/local/tmp/" + tag + "_" + i + ".apk";
                long size = new File(apkPaths.get(i)).length();
                String writeCmd = "pm install-write -S " + size + " " + sessionId + " split" + i + " " + ShellQuote.escapeShellArg(tmpPath);
                ShellResult writeResult = rm.execute(writeCmd);
                if (!writeResult.isSuccess()) {
                    rm.execute("pm install-abandon " + sessionId);
                    throw new IOException("Failed to stage split APK " + i + ": " + writeResult.error() + " " + writeResult.output());
                }
            }

            ShellResult commitResult = rm.execute("pm install-commit " + sessionId);
            String out = commitResult.output() != null ? commitResult.output() : "";
            boolean warnedSuccess = out.contains("Completed with warning") && !out.contains("Failure");
            if (!warnedSuccess && (!commitResult.isSuccess() || (!out.contains("Success") && !out.contains("Session")))) {
                throw new IOException("Install failed: " + commitResult.error() + " " + out);
            }
            lastInstallWarning = (warnedSuccess || out.contains("Warning:")) ? out.trim() : "";
        } finally {
            cleanupInstallTag(tag, apkPaths.size());
        }
    }

    private volatile String lastInstallWarning = "";

    public String getLastInstallWarning() {
        return lastInstallWarning;
    }

    private void cleanupInstallTag(String tag, int count) {
        StringBuilder cleanup = new StringBuilder();
        for (int i = 0; i < count; i++) {
            cleanup.append("rm -f ").append(ShellQuote.escapeShellArg("/data/local/tmp/" + tag + "_" + i + ".apk")).append(";");
        }
        cleanup.append("rm -f '/data/local/tmp/_split_").append(0).append(".apk';");
        cleanup.append("rm -f '/data/local/tmp/_install.apk'");
        try {
            rm.executeWithInput(cleanup.toString(), null);
        } catch (Exception ignored) {
        }
    }

    private static String parseSessionId(String output) {
        return RootShellRules.defaultInstance.parseSessionId(output);
    }

    public void installSplitSilent(List<String> apkPaths) throws IOException {
        installWithInstaller(apkPaths, null, 0x2);
    }
}
