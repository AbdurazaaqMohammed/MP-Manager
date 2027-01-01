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

/** W-13 RM chain pass C (R17+R18): package-manager and system operations extracted from RootManager. Collaborator holds back-ref {@code rm}. Bodies byte-identical modulo rm.-qualification of shell members. */
final class RootPmOps {
    private final RootManager rm;

    RootPmOps(RootManager manager) {
        this.rm = manager;
    }

    public void uninstallSilent(String packageName) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        if (PackageGuards.isCriticalPackage(packageName)) {
            throw new IOException("Blocked: refusing to uninstall critical system app: " + packageName);
        }
        ShellResult result = rm.executeWithInput("pm uninstall " + ShellQuote.escapeShellArg(packageName), null);
        if (!result.isSuccess() || !result.output().contains("Success")) {
            throw new IOException("Uninstall failed: " + result.error() + " " + result.output());
        }
    }

    public void clearAppData(String packageName) throws IOException {
        pmSimple("clear data of", "pm clear", "clear data", packageName);
    }

    public void forceStopApp(String packageName) throws IOException {
        pmSimple("force stop", "am force-stop", "force stop", packageName);
    }

    public void enableApp(String packageName) throws IOException {
        pmSimple(null, "pm enable", "enable", packageName);
    }

    public void disableApp(String packageName) throws IOException {
        pmSimple("disable", "pm disable-user --user 0", "disable", packageName);
    }

    /**
     * Guards a package operation, runs one {@code pm}/{@code am} command and
     * wraps failures. {@code guardVerb} null skips the critical-package check
     * (enable is safe on any package).
     */
    private void pmSimple(String guardVerb, String command, String label, String packageName) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        if (guardVerb != null && PackageGuards.isCriticalPackage(packageName)) {
            throw new IOException("Blocked: refusing to " + guardVerb + " critical system app: " + packageName);
        }
        ShellResult result = rm.execute(command + " " + ShellQuote.escapeShellArg(packageName));
        if (!result.isSuccess()) throw new IOException(label + " failed: " + result.error());
    }

    public List<String> getAppApkPaths(String packageName) {
        List<String> out = new ArrayList<>();
        if (!PackageGuards.isPackageNameValid(packageName)) return out;
        ShellResult result = rm.executeFs("pm path " + ShellQuote.escapeShellArg(packageName), 30);
        if (result != null && result.isSuccess() && result.output() != null) {
            String output = result.output();
            int start = 0;
            while (start <= output.length()) {
                int nl = output.indexOf((char) 10, start);
                String line = nl < 0 ? output.substring(start) : output.substring(start, nl);
                if (nl < 0) start = output.length() + 1;
                else start = nl + 1;
                String t = line.trim();
                if (t.endsWith(String.valueOf((char) 13))) t = t.substring(0, t.length() - 1).trim();
                if (t.startsWith("package:")) t = t.substring(8).trim();
                if (!t.isEmpty()) out.add(t);
            }
        }
        return out;
    }

    public String getAppUid(String packageName) {
        if (!PackageGuards.isPackageNameValid(packageName)) return null;
        ShellResult dump = rm.executeFs("pm dump " + ShellQuote.escapeShellArg(packageName), 30);
        if (dump != null && dump.isSuccess() && dump.output() != null) {
            String uid = RootShellRules.defaultInstance.findUidInDump(dump.output());
            if (uid != null) return uid;
        }
        ShellResult statResult = rm.executeFs("stat -c %u " + ShellQuote.escapeShellArg("/data/data/" + packageName), 30);
        if (statResult != null && statResult.isSuccess() && statResult.output() != null) {
            String t = statResult.output().trim();
            if (!t.isEmpty()) return t;
        }
        return null;
    }

    public List<String> getAppDataDirs(String packageName) {
        List<String> dirs = new ArrayList<>();
        if (!PackageGuards.isPackageNameValid(packageName)) return dirs;
        // /data/data, /data/user/0 and /data/user_de/0 are the same dir seen
        // through different mount views (likewise /sdcard vs
        // /storage/emulated/0), so return at most one per group to avoid
        // showing duplicates. First candidate in each group wins.
        String[][] groups = {
                {
                        "/data/data/" + packageName,
                        "/data/user/0/" + packageName,
                        "/data/user_de/0/" + packageName,
                },
                {
                        "/sdcard/Android/data/" + packageName,
                        "/storage/emulated/0/Android/data/" + packageName,
                },
        };
        for (String[] candidates : groups) {
            for (String path : candidates) {
                ShellResult result = rm.executeFs("test -d " + ShellQuote.escapeShellArg(path) + " && echo exists", 30);
                if (result != null && result.isSuccess() && result.output() != null
                        && "exists".equals(result.output().trim())) {
                    dirs.add(path);
                    break;
                }
            }
        }
        return dirs;
    }

    public List<String> getInstalledPackages() throws IOException {
        ShellResult result = rm.execute("pm list packages -f");
        if (!result.isSuccess()) throw new IOException("list packages failed: " + result.error());
        List<String> packages = new ArrayList<>();
        for (String line : result.output().split("\n")) {
            if (line.startsWith("package:")) {
                packages.add(line.substring(8).trim());
            }
        }
        return packages;
    }

    public void reboot(String mode) throws IOException {
        if (!RootManager.isRebootModeValid(mode)) {
            throw new IOException("Invalid reboot mode: " + mode);
        }
        String cmd;
        if (TextUtils.isEmpty(mode)) {
            cmd = "reboot";
        } else {
            cmd = "reboot " + mode;
        }
        ShellResult result = rm.execute(cmd);
        if (!result.isSuccess()) throw new IOException("reboot failed: " + result.error());
    }

    public String getBuildProp() throws IOException {
        return rm.readFile("/system/build.prop");
    }

    public void backupAppData(String packageName, String outputPath) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        ShellResult result = rm.execute("tar -cf " + ShellQuote.escapeShellArg(outputPath) + " -C /data/data " + ShellQuote.escapeShellArg(packageName), 120);
        if (!result.isSuccess()) throw new IOException("backup failed: " + result.error());
    }

    public void restoreAppData(String packageName, String archivePath) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        ShellResult listResult = rm.execute("tar -tf " + ShellQuote.escapeShellArg(archivePath) + " 2>/dev/null", 60);
        if (!listResult.isSuccess()) {
            throw new IOException("Cannot list archive: " + listResult.error());
        }
        for (String member : listResult.output().split("\n")) {
            String m = member.trim();
            if (m.isEmpty() || m.equals(".") || m.equals("./")) continue;
            if (m.startsWith("/")) {
                throw new IOException("Blocked: archive contains absolute entry: " + m);
            }
            for (String seg : m.split("/")) {
                if (seg.equals("..")) {
                    throw new IOException("Blocked: archive contains parent entry: " + m);
                }
            }
        }
        ShellResult result = rm.execute("tar -xf " + ShellQuote.escapeShellArg(archivePath) + " -C /data/data", 120);
        if (!result.isSuccess()) throw new IOException("restore failed: " + result.error());
        String dataPath = "/data/data/" + packageName;
        ShellResult existsCheck = rm.execute("test -d " + ShellQuote.escapeShellArg(dataPath) + " && echo yes || echo no");
        if (existsCheck.isSuccess() && "yes".equals(existsCheck.output().trim())) {
            rm.execute("chmod -R 771 " + ShellQuote.escapeShellArg(dataPath));
            rm.execute("chown -R $(stat -c %U:%G " + ShellQuote.escapeShellArg(dataPath) + " 2>/dev/null || echo system:system) " + ShellQuote.escapeShellArg(dataPath));
        }
    }
}
