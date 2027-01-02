package io.github.abdu.privilege.internal;

import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.text.ShellQuote;
import io.github.abdu.domain.tools.shell.RootPathRules;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

// RootManager root path stat and listing queries. Bodies move verbatim from RootManager.
public final class RootFsInfoOps {

    private RootFsInfoOps() {
    }

    public static List<String> listFiles(RootManager host, String path) throws IOException {
        ShellResult result = RootExecOps.executeFs(host, "ls -1 " + ShellQuote.escapeShellArg(path), 30);
        if (!result.isSuccess()) throw new IOException("Failed to list: " + result.error());
        List<String> files = new ArrayList<>();
        for (String line : result.output().split("\n")) {
            if (!line.trim().isEmpty()) files.add(line.trim());
        }
        return files;
    }

    public static List<String> listFilesDetailed(RootManager host, String path) throws IOException {
        ShellResult result = RootExecOps.executeFs(host, "ls -la " + ShellQuote.escapeShellArg(path), 30);
        if (!result.isSuccess()) throw new IOException("Failed to list: " + result.error());
        List<String> entries = new ArrayList<>();
        for (String line : result.output().split("\n")) {
            if (!line.trim().isEmpty()) entries.add(line);
        }
        return entries;
    }

    public static boolean exists(RootManager host, String path) {
        RootManager.RootEntry nativeStat = NativeRootManager.stat(host.context, path);
        if (nativeStat != null) return nativeStat.exists();
        ShellResult result = RootExecOps.executeFs(host, "test -e " + ShellQuote.escapeShellArg(emulatedAlias(host, path)) + " && echo yes || echo no", 30);
        return result.isSuccess() && result.output().trim().equals("yes");
    }

    public static boolean isDirectory(RootManager host, String path) {
        if (path == null || path.isEmpty()) return false;
        try {
            File f = new File(path);
            if (f.exists() && f.isDirectory()) return true;
        } catch (Exception ignored) {}
        if (!RootAccessOps.isRootAvailable(host)) return false;
        RootManager.RootEntry nativeStat = NativeRootManager.stat(host.context, path);
        if (nativeStat != null) return nativeStat.isDirectory();
        ShellResult result = RootExecOps.executeFs(host, "( [ -d " + ShellQuote.escapeShellArg(path) + " ] || [ -d " + ShellQuote.escapeShellArg(path) + "/ ] ) && echo yes || echo no", 15);
        return result.isSuccess() && result.output() != null && result.output().trim().equals("yes");
    }

    public static boolean isFile(RootManager host, String path) {
        RootManager.RootEntry nativeStat = NativeRootManager.stat(host.context, path);
        if (nativeStat != null) return nativeStat.isFile();
        ShellResult result = RootExecOps.executeFs(host, "test -f " + ShellQuote.escapeShellArg(emulatedAlias(host, path)) + " && echo yes || echo no", 30);
        return result.isSuccess() && result.output().trim().equals("yes");
    }

    public static long getFileSize(RootManager host, String path) {
        RootManager.RootEntry nativeStat = NativeRootManager.stat(host.context, path);
        if (nativeStat != null) return nativeStat.exists() ? nativeStat.length() : -1L;
        ShellResult result = RootExecOps.executeFs(host, "stat -c %s " + ShellQuote.escapeShellArg(emulatedAlias(host, path)), 30);
        if (result.isSuccess()) {
            try {
                return Long.parseLong(result.output().trim());
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    static String emulatedAlias(RootManager host, String path) { return RootPathRules.defaultInstance.emulatedAlias(path); }

    public static String getPermissions(RootManager host, String path) {
        RootManager.RootEntry nativeStat = NativeRootManager.stat(host.context, path);
        if (nativeStat != null) return nativeStat.exists() ? nativeStat.mode() : null;
        ShellResult result = RootExecOps.executeFs(host, "stat -c %a " + ShellQuote.escapeShellArg(emulatedAlias(host, path)), 30);
        if (!result.isSuccess() && !path.equals(emulatedAlias(host, path))) {
            result = RootExecOps.executeFs(host, "stat -c %a " + ShellQuote.escapeShellArg(path), 30);
        }
        return result.isSuccess() ? result.output().trim() : null;
    }

    public static String getOwner(RootManager host, String path) {
        MpioServeClient.ExtendedStat ext = NativeRootManager.rootStatExtended(host.context, path);
        if (ext != null && ext.exists() && ext.owner() != null && !ext.owner().isEmpty()) {
            return ext.owner() + ":" + (ext.group() == null ? "" : ext.group());
        }
        ShellResult result = RootExecOps.executeFs(host, "stat -c %U:%G " + ShellQuote.escapeShellArg(path), 30);
        return result.isSuccess() ? result.output().trim() : null;
    }

    public static File[] listRootFiles(RootManager host, String path) {
        ShellResult result = RootExecOps.executeFs(host, "ls -1a " + ShellQuote.escapeShellArg(path), 30);
        if (!result.isSuccess() || result.output() == null) return null;

        String[] names = result.output().split("\\r?\\n");
        List<File> files = new ArrayList<>();
        for (String name : names) {
            String trimmed = name.trim();
            if (trimmed.isEmpty() || trimmed.equals(".") || trimmed.equals("..")) continue;
            files.add(new File(path, trimmed));
        }
        return files.toArray(new File[0]);
    }
}
