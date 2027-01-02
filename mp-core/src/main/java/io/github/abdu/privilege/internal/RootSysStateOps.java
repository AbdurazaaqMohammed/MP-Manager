package io.github.abdu.privilege.internal;

import android.text.TextUtils;

import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.text.PackageGuards;
import io.github.abdu.util.text.ShellQuote;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

// RootManager system control and user/group queries. Bodies move verbatim from RootManager.
public final class RootSysStateOps {

    private RootSysStateOps() {
    }

    public static void reboot(RootManager host, String mode) throws IOException {
        if (!RootFsMutateOps.isRebootModeValid(host, mode)) {
            throw new IOException("Invalid reboot mode: " + mode);
        }
        String cmd;
        if (TextUtils.isEmpty(mode)) {
            cmd = "reboot";
        } else {
            cmd = "reboot " + mode;
        }
        ShellResult result = RootExecOps.execute(host, cmd);
        if (!result.isSuccess()) throw new IOException("reboot failed: " + result.error());
    }

    public static List<String> getRunningProcesses(RootManager host) throws IOException {
        ShellResult result = RootExecOps.execute(host, "ps -A -o PID,USER,NAME");
        if (!result.isSuccess()) throw new IOException("ps failed: " + result.error());
        List<String> processes = new ArrayList<>();
        for (String line : result.output().split("\n")) {
            if (!line.trim().isEmpty()) processes.add(line.trim());
        }
        return processes;
    }

    public static String getBuildProp(RootManager host) throws IOException {
        return RootFileIoOps.readFile(host, "/system/build.prop");
    }

    public static boolean isSystemRemountedRW(RootManager host) {
        ShellResult result = RootExecOps.execute(host, "mount | grep ' /system '");
        return result.isSuccess() && result.output().contains("rw");
    }

    public static void backupAppData(RootManager host, String packageName, String outputPath) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        ShellResult result = RootExecOps.execute(host, "tar -cf " + ShellQuote.escapeShellArg(outputPath) + " -C /data/data " + ShellQuote.escapeShellArg(packageName), 120);
        if (!result.isSuccess()) throw new IOException("backup failed: " + result.error());
    }

    public static void restoreAppData(RootManager host, String packageName, String archivePath) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        ShellResult listResult = RootExecOps.execute(host, "tar -tf " + ShellQuote.escapeShellArg(archivePath) + " 2>/dev/null", 60);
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
        ShellResult result = RootExecOps.execute(host, "tar -xf " + ShellQuote.escapeShellArg(archivePath) + " -C /data/data", 120);
        if (!result.isSuccess()) throw new IOException("restore failed: " + result.error());
        String dataPath = "/data/data/" + packageName;
        ShellResult existsCheck = RootExecOps.execute(host, "test -d " + ShellQuote.escapeShellArg(dataPath) + " && echo yes || echo no");
        if (existsCheck.isSuccess() && "yes".equals(existsCheck.output().trim())) {
            RootExecOps.execute(host, "chmod -R 771 " + ShellQuote.escapeShellArg(dataPath));
            RootExecOps.execute(host, "chown -R $(stat -c %U:%G " + ShellQuote.escapeShellArg(dataPath) + " 2>/dev/null || echo system:system) " + ShellQuote.escapeShellArg(dataPath));
        }
    }

    public static String getMountInfo(RootManager host) throws IOException {
        ShellResult result = RootExecOps.execute(host, "mount");
        return result.isSuccess() ? result.output() : "";
    }

    public static boolean isMountedRW(RootManager host, String mountPoint) {
        ShellResult result = RootExecOps.execute(host, "mount | grep ' " + mountPoint + " '");
        return result.isSuccess() && result.output().contains("rw");
    }

    public static List<String> listUsers(RootManager host) throws IOException {
        List<String> users = new ArrayList<>();
        String[][] paths = {
                {"/etc/passwd"},
                {"/system/etc/passwd"},
                {"/apex/com.android.runtime/etc/passwd"},
                {"/system/bin/toybox", "cat /etc/passwd"}
        };
        for (String[] cmd : paths) {
            try {
                ShellResult r = RootExecOps.execute(host, "cat " + ShellQuote.escapeShellArg(cmd[0]) + " 2>/dev/null");
                if (r.isSuccess() && !r.output().trim().isEmpty()) {
                    parsePasswd(host, r.output(), users);
                    if (!users.isEmpty()) return users;
                }
            } catch (Exception ignored) {}
        }
        users.add("root (0)");
        users.add("daemon (1)");
        users.add("system (1000)");
        users.add("shell (2000)");
        users.add("media_rw (1023)");
        users.add("app (10000)");
        users.add("nobody (65534)");
        return users;
    }

    public static void parsePasswd(RootManager host, String content, List<String> users) {
        for (String line : content.split("\n")) {
            String[] parts = line.split(":");
            if (parts.length >= 3 && !parts[0].trim().isEmpty()) {
                String name = parts[0].trim();
                String uid = parts[2].trim();
                if (uid.matches("\\d+")) {
                    String entry = name + " (" + uid + ")";
                    boolean exists = false;
                    for (String u : users) {
                        if (u.equals(entry)) { exists = true; break; }
                    }
                    if (!exists) users.add(entry);
                }
            }
        }
    }

    public static List<String> listGroups(RootManager host) throws IOException {
        List<String> groups = new ArrayList<>();
        String[] paths = {
                "/etc/group",
                "/system/etc/group",
                "/apex/com.android.runtime/etc/group"
        };
        for (String path : paths) {
            try {
                ShellResult r = RootExecOps.execute(host, "cat " + ShellQuote.escapeShellArg(path) + " 2>/dev/null");
                if (r.isSuccess() && !r.output().trim().isEmpty()) {
                    parseGroup(host, r.output(), groups);
                    if (!groups.isEmpty()) return groups;
                }
            } catch (Exception ignored) {}
        }
        ShellResult idResult = RootExecOps.execute(host, "id 2>/dev/null");
        if (idResult.isSuccess() && !idResult.output().trim().isEmpty()) {
            String output = idResult.output();
            int gidsStart = output.indexOf("groups=");
            if (gidsStart > 0) {
                String gidsStr = output.substring(gidsStart + 7);
                for (String token : gidsStr.split("[,\\s]+")) {
                    token = token.trim();
                    if (token.isEmpty()) continue;
                    String gid = token.contains("(") ? token.substring(0, token.indexOf("(")) : token;
                    String name = token.contains("(") && token.contains(")")
                            ? token.substring(token.indexOf("(") + 1, token.indexOf(")"))
                            : "gid" + gid;
                    if (gid.matches("\\d+")) {
                        groups.add(name + " (" + gid + ")");
                    }
                }
            }
        }
        if (groups.isEmpty()) {
            groups.add("root (0)");
            groups.add("daemon (1)");
            groups.add("system (1000)");
            groups.add("shell (2000)");
            groups.add("media_rw (1023)");
            groups.add("log (1007)");
            groups.add("radio (1001)");
            groups.add("bluetooth (1002)");
            groups.add("sdcard_rw (1015)");
            groups.add("nobody (65534)");
        }
        return groups;
    }

    public static void parseGroup(RootManager host, String content, List<String> groups) {
        for (String line : content.split("\n")) {
            String[] parts = line.split(":");
            if (parts.length >= 3 && !parts[0].trim().isEmpty()) {
                String name = parts[0].trim();
                String gid = parts[2].trim();
                if (gid.matches("\\d+")) {
                    String entry = name + " (" + gid + ")";
                    boolean exists = false;
                    for (String g : groups) {
                        if (g.equals(entry)) { exists = true; break; }
                    }
                    if (!exists) groups.add(entry);
                }
            }
        }
    }
}
