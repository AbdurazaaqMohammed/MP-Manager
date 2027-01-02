package io.github.abdu.privilege.internal;

import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.text.ShellQuote;

import java.io.File;

// RootManager root entry stat and needs-root checks. Bodies move verbatim from RootManager.
public final class RootEntryStatOps {

    private RootEntryStatOps() {
    }

    public static boolean needsRootFor(RootManager host, String path) {
        if (path == null || path.isEmpty()) return false;
        try {
            File f = new File(path);
            if (f.exists() && f.canRead()) return false;
        } catch (Exception ignored) {
        }
        if (!RootAccessOps.isRootFileOpsEnabled(host) || !RootAccessOps.isRootAvailable(host)) return false;
        try {
            return RootFsInfoOps.exists(host, path);
        } catch (Exception e) {
            return false;
        }
    }

    public static RootManager.RootEntry statEntry(RootManager host, String path) {
        if (path == null || path.isEmpty() || !RootAccessOps.isRootUsable(host)) {
            return new RootManager.RootEntry(path, false, false, false, 0L, 0L, null);
        }
        RootManager.RootEntry nativeStat = NativeRootManager.stat(host.context, path);
        if (nativeStat != null) return nativeStat;
        try {
            ShellResult r = RootExecOps.executeFs(host, "stat -L -c '%n\037%F\037%s\037%Y\037%a' "
                    + ShellQuote.escapeShellArg(RootFsInfoOps.emulatedAlias(host, path)) + " 2>/dev/null", 30);
            if (r.isSuccess() && r.output() != null && !r.output().trim().isEmpty()) {
                String line = r.output().split("\\r?\\n")[0];
                String[] parts = line.split("\037", -1);
                if (parts.length >= 5) {
                    String type = parts[1].trim();
                    long size;
                    long mtime;
                    try {
                        size = Long.parseLong(parts[2].trim());
                    } catch (NumberFormatException e) {
                        size = 0L;
                    }
                    try {
                        mtime = Long.parseLong(parts[3].trim()) * 1000L;
                    } catch (NumberFormatException e) {
                        mtime = 0L;
                    }
                    boolean dir = "directory".equalsIgnoreCase(type);
                    boolean reg = "regular file".equalsIgnoreCase(type)
                            || "regular empty file".equalsIgnoreCase(type);
                    return new RootManager.RootEntry(path, true, dir, reg || (!dir && !"directory".equalsIgnoreCase(type)
                            && !"unknown".equalsIgnoreCase(type) && RootFsInfoOps.isFile(host, path)),
                            size, mtime, parts[4].trim());
                }
            }
        } catch (Exception ignored) {
        }
        // Fallback: separate tests (slower but portable).
        try {
            boolean ex = RootFsInfoOps.exists(host, path);
            if (!ex) return new RootManager.RootEntry(path, false, false, false, 0L, 0L, null);
            boolean dir = RootFsInfoOps.isDirectory(host, path);
            boolean file = !dir && RootFsInfoOps.isFile(host, path);
            long size = dir ? 0L : RootFsInfoOps.getFileSize(host, path);
            return new RootManager.RootEntry(path, true, dir, file, Math.max(0L, size), 0L, RootFsInfoOps.getPermissions(host, path));
        } catch (Exception ignored) {
            return new RootManager.RootEntry(path, false, false, false, 0L, 0L, null);
        }
    }
}
