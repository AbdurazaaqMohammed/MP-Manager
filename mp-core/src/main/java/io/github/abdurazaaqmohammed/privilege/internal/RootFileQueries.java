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

/** W-13 RM chain pass B (R10+R19): single-path stat queries, needsRootFor and statEntry extracted from RootManager. Collaborator holds back-ref {@code rm}. Bodies byte-identical modulo rm.-qualification of shell members. */
final class RootFileQueries {
    private final RootManager rm;

    RootFileQueries(RootManager manager) {
        this.rm = manager;
    }

    public List<String> listFiles(String path) throws IOException {
        ShellResult result = rm.executeFs("ls -1 " + ShellQuote.escapeShellArg(path), 30);
        if (!result.isSuccess()) throw new IOException("Failed to list: " + result.error());
        List<String> files = new ArrayList<>();
        for (String line : result.output().split("\n")) {
            if (!line.trim().isEmpty()) files.add(line.trim());
        }
        return files;
    }

    public boolean exists(String path) {
        RootManager.RootEntry nativeStat = NativeRootManager.stat(rm.context, path);
        if (nativeStat != null) return nativeStat.exists();
        ShellResult result = rm.executeFs("test -e " + ShellQuote.escapeShellArg(RootManager.emulatedAlias(path)) + " && echo yes || echo no", 30);
        return result.isSuccess() && result.output().trim().equals("yes");
    }

    public boolean isDirectory(String path) {
        if (path == null || path.isEmpty()) return false;
        try {
            File f = new File(path);
            if (f.exists() && f.isDirectory()) return true;
        } catch (Exception ignored) {}
        if (!rm.isRootAvailable()) return false;
        RootManager.RootEntry nativeStat = NativeRootManager.stat(rm.context, path);
        if (nativeStat != null) return nativeStat.isDirectory();
        ShellResult result = rm.executeFs("( [ -d " + ShellQuote.escapeShellArg(path) + " ] || [ -d " + ShellQuote.escapeShellArg(path) + "/ ] ) && echo yes || echo no", 15);
        return result.isSuccess() && result.output() != null && result.output().trim().equals("yes");
    }

    public boolean isFile(String path) {
        RootManager.RootEntry nativeStat = NativeRootManager.stat(rm.context, path);
        if (nativeStat != null) return nativeStat.isFile();
        ShellResult result = rm.executeFs("test -f " + ShellQuote.escapeShellArg(RootManager.emulatedAlias(path)) + " && echo yes || echo no", 30);
        return result.isSuccess() && result.output().trim().equals("yes");
    }

    public long getFileSize(String path) {
        RootManager.RootEntry nativeStat = NativeRootManager.stat(rm.context, path);
        if (nativeStat != null) return nativeStat.exists() ? nativeStat.length() : -1L;
        ShellResult result = rm.executeFs("stat -c %s " + ShellQuote.escapeShellArg(RootManager.emulatedAlias(path)), 30);
        if (result.isSuccess()) {
            try {
                return Long.parseLong(result.output().trim());
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    public String getPermissions(String path) {
        RootManager.RootEntry nativeStat = NativeRootManager.stat(rm.context, path);
        if (nativeStat != null) return nativeStat.exists() ? nativeStat.mode() : null;
        ShellResult result = rm.executeFs("stat -c %a " + ShellQuote.escapeShellArg(RootManager.emulatedAlias(path)), 30);
        if (!result.isSuccess() && !path.equals(RootManager.emulatedAlias(path))) {
            result = rm.executeFs("stat -c %a " + ShellQuote.escapeShellArg(path), 30);
        }
        return result.isSuccess() ? result.output().trim() : null;
    }

    public String getOwner(String path) {
        MpioServeClient.ExtendedStat ext = NativeRootManager.rootStatExtended(rm.context, path);
        if (ext != null && ext.exists() && ext.owner() != null && !ext.owner().isEmpty()) {
            return ext.owner() + ":" + (ext.group() == null ? "" : ext.group());
        }
        ShellResult result = rm.executeFs("stat -c %U:%G " + ShellQuote.escapeShellArg(path), 30);
        return result.isSuccess() ? result.output().trim() : null;
    }

    public boolean needsRootFor(String path) {
        if (path == null || path.isEmpty()) return false;
        try {
            File f = new File(path);
            if (f.exists() && f.canRead()) return false;
        } catch (Exception ignored) {
        }
        if (!rm.isRootFileOpsEnabled() || !rm.isRootAvailable()) return false;
        try {
            return exists(path);
        } catch (Exception e) {
            return false;
        }
    }

    public RootManager.RootEntry statEntry(String path) {
        if (path == null || path.isEmpty() || !rm.isRootUsable()) {
            return new RootManager.RootEntry(path, false, false, false, 0L, 0L, null);
        }
        RootManager.RootEntry nativeStat = NativeRootManager.stat(rm.context, path);
        if (nativeStat != null) return nativeStat;
        try {
            ShellResult r = rm.executeFs("stat -L -c '%n\037%F\037%s\037%Y\037%a' "
                    + ShellQuote.escapeShellArg(RootManager.emulatedAlias(path)) + " 2>/dev/null", 30);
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
                            && !"unknown".equalsIgnoreCase(type) && isFile(path)),
                            size, mtime, parts[4].trim());
                }
            }
        } catch (Exception ignored) {
        }
        // Fallback: separate tests (slower but portable).
        try {
            boolean ex = exists(path);
            if (!ex) return new RootManager.RootEntry(path, false, false, false, 0L, 0L, null);
            boolean dir = isDirectory(path);
            boolean file = !dir && isFile(path);
            long size = dir ? 0L : getFileSize(path);
            return new RootManager.RootEntry(path, true, dir, file, Math.max(0L, size), 0L, getPermissions(path));
        } catch (Exception ignored) {
            return new RootManager.RootEntry(path, false, false, false, 0L, 0L, null);
        }
    }
}
