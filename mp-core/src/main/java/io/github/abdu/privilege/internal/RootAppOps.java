package io.github.abdu.privilege.internal;

import io.github.abdu.domain.tools.shell.RootShellRules;
import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.text.PackageGuards;
import io.github.abdu.util.text.ShellQuote;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

// RootManager per app package queries and state commands. Bodies move verbatim from RootManager.
public final class RootAppOps {

    private RootAppOps() {
    }

    public static void uninstallSilent(RootManager host, String packageName) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        if (PackageGuards.isCriticalPackage(packageName)) {
            throw new IOException("Blocked: refusing to uninstall critical system app: " + packageName);
        }
        ShellResult result = RootExecOps.executeWithInput(host, "pm uninstall " + ShellQuote.escapeShellArg(packageName), null);
        if (!result.isSuccess() || !result.output().contains("Success")) {
            throw new IOException("Uninstall failed: " + result.error() + " " + result.output());
        }
    }

    public static void clearAppData(RootManager host, String packageName) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        if (PackageGuards.isCriticalPackage(packageName)) {
            throw new IOException("Blocked: refusing to clear data of critical system app: " + packageName);
        }
        ShellResult result = RootExecOps.execute(host, "pm clear " + ShellQuote.escapeShellArg(packageName));
        if (!result.isSuccess()) throw new IOException("clear data failed: " + result.error());
    }

    public static void forceStopApp(RootManager host, String packageName) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        if (PackageGuards.isCriticalPackage(packageName)) {
            throw new IOException("Blocked: refusing to force stop critical system app: " + packageName);
        }
        ShellResult result = RootExecOps.execute(host, "am force-stop " + ShellQuote.escapeShellArg(packageName));
        if (!result.isSuccess()) throw new IOException("force stop failed: " + result.error());
    }

    public static void enableApp(RootManager host, String packageName) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        ShellResult result = RootExecOps.execute(host, "pm enable " + ShellQuote.escapeShellArg(packageName));
        if (!result.isSuccess()) throw new IOException("enable failed: " + result.error());
    }

    public static void disableApp(RootManager host, String packageName) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        if (PackageGuards.isCriticalPackage(packageName)) {
            throw new IOException("Blocked: refusing to disable critical system app: " + packageName);
        }
        ShellResult result = RootExecOps.execute(host, "pm disable-user --user 0 " + ShellQuote.escapeShellArg(packageName));
        if (!result.isSuccess()) throw new IOException("disable failed: " + result.error());
    }

    public static String getAppApkPath(RootManager host, String packageName) throws IOException {
        List<String> all = getAppApkPaths(host, packageName);
        return all.isEmpty() ? null : all.get(0);
    }

    public static List<String> getAppApkPaths(RootManager host, String packageName) {
        List<String> out = new ArrayList<>();
        if (!PackageGuards.isPackageNameValid(packageName)) return out;
        ShellResult result = RootExecOps.executeFs(host, "pm path " + ShellQuote.escapeShellArg(packageName), 30);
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

    public static String getAppUid(RootManager host, String packageName) {
        if (!PackageGuards.isPackageNameValid(packageName)) return null;
        ShellResult dump = RootExecOps.executeFs(host, "pm dump " + ShellQuote.escapeShellArg(packageName), 30);
        if (dump != null && dump.isSuccess() && dump.output() != null) {
            String uid = findUidInDump(dump.output());
            if (uid != null) return uid;
        }
        ShellResult statResult = RootExecOps.executeFs(host, "stat -c %u " + ShellQuote.escapeShellArg("/data/data/" + packageName), 30);
        if (statResult != null && statResult.isSuccess() && statResult.output() != null) {
            String t = statResult.output().trim();
            if (!t.isEmpty()) return t;
        }
        return null;
    }

    public static String findUidInDump(String dump) {
        return RootShellRules.defaultInstance.findUidInDump(dump);
    }

    public static List<String> getAppDataDirs(RootManager host, String packageName) {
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
                ShellResult result = RootExecOps.executeFs(host, "test -d " + ShellQuote.escapeShellArg(path) + " && echo exists", 30);
                if (result != null && result.isSuccess() && result.output() != null
                        && "exists".equals(result.output().trim())) {
                    dirs.add(path);
                    break;
                }
            }
        }
        return dirs;
    }

    public static List<String> getInstalledPackages(RootManager host) throws IOException {
        ShellResult result = RootExecOps.execute(host, "pm list packages -f");
        if (!result.isSuccess()) throw new IOException("list packages failed: " + result.error());
        List<String> packages = new ArrayList<>();
        for (String line : result.output().split("\n")) {
            if (line.startsWith("package:")) {
                packages.add(line.substring(8).trim());
            }
        }
        return packages;
    }

    public static void remountSystem(RootManager host, boolean rw) throws IOException {
        String cmd = rw ? "mount -o remount,rw /system" : "mount -o remount,ro /system";
        ShellResult result = RootExecOps.execute(host, cmd);
        if (!result.isSuccess()) throw new IOException("remount failed: " + result.error());
    }
}
