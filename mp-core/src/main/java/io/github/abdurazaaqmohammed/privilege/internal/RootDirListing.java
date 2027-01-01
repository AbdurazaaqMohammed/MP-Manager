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

/** W-13 RM chain pass D (R21+R23+R24): fresh and fallback root listings extracted from RootManager. Collaborator holds back-ref {@code rm}. Bodies byte-identical modulo rm.-qualification of shell members. */
final class RootDirListing {
    private final RootManager rm;

    RootDirListing(RootManager manager) {
        this.rm = manager;
    }

    File[] listRootFilesFresh(String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !rm.isRootUsable()) return null;
        String actual = RootManager.emulatedAlias(dirPath);
        boolean remappedAlias = !actual.equals(dirPath);
        File[] nativeFiles = NativeRootManager.listDir(rm.context, actual);
        if (!isAppDataDir(actual)) {
            if (nativeFiles != null) {
                return remappedAlias ? remapParent(nativeFiles, dirPath) : nativeFiles;
            }
            File[] primary = listRootFilesLsLong(actual);
            if (primary != null) return remapParent(primary, dirPath);
            // Only fall back when listing actually failed (null), never for valid empty folders.
            File[] detailed = listRootFilesDetailed(actual);
            if (detailed != null) return remapParent(detailed, dirPath);
            File[] portable = listRootFilesPortable(actual);
            return portable != null ? remapParent(portable, dirPath) : null;
        }
        // The real directory listing is authoritative no matter how small it is.
        File[] primary = nativeFiles != null ? nativeFiles : listRootFilesLsLong(actual);
        if (primary != null && primary.length > 0) {
            return (nativeFiles != null && !remappedAlias) ? primary : remapParent(primary, dirPath);
        }
        File[] explicit = listAppDataDirsExplicit(actual);
        File[] merged = unionRootFiles(primary, explicit);
        if (merged != null && merged.length > 0) return remapParent(merged, dirPath);
        File[] detailed = listRootFilesDetailed(actual);
        if (detailed != null) return remapParent(detailed, dirPath);
        File[] portable = listRootFilesPortable(actual);
        return remapParent(unionRootFiles(merged, portable), dirPath);
    }

    private static File[] remapParent(File[] files, String newParent) {
        if (files == null) return null;
        String cleanParent = (newParent != null && newParent.endsWith("/") && newParent.length() > 1)
                ? newParent.substring(0, newParent.length() - 1) : newParent;
        for (int i = 0; i < files.length; i++) {
            File f = files[i];
            if (f == null) continue;
            if (f instanceof RootFile) {
                RootFile r = (RootFile) f;
                files[i] = new RootFile(cleanParent, r.getName(), r.exists(), r.isDirectory(), r.isFile(), r.length(), r.lastModified(), r.getRootMode(), r.isLink());
            } else {
                files[i] = new File(cleanParent, f.getName());
            }
        }
        return files;
    }

    private File[] listRootFilesLsLong(String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !rm.isRootUsable()) return null;
        String cleanPath = (dirPath.endsWith("/") && dirPath.length() > 1)
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        ShellResult result = rm.executeFs(LsListingSupport.buildSingleCallLsCommand(cleanPath), 15);
        if (!result.isSuccess() || result.output() == null) return null;
        return LsListingSupport.parseLsWithLinksOutput(cleanPath, result.output(), false);
    }

    private static boolean isAppDataDir(String dirPath) {
        return RootShellRules.defaultInstance.isAppDataDir(dirPath);
    }

    private static File[] unionRootFiles(File[] a, File[] b) {
        LinkedHashMap<String, File> map = new LinkedHashMap<>();
        if (a != null) {
            for (File f : a) {
                if (f != null && !map.containsKey(f.getName())) map.put(f.getName(), f);
            }
        }
        if (b != null) {
            for (File f : b) {
                if (f != null && !map.containsKey(f.getName())) map.put(f.getName(), f);
            }
        }
        if (map.isEmpty()) return a != null ? a : b;
        return map.values().toArray(new File[0]);
    }

    public File[] listAppDataDirsExplicit(String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !rm.isRootUsable()) return null;
        String base = dirPath.endsWith("/") && dirPath.length() > 1
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        List<String> pkgs = new ArrayList<>();
        // Enumerate the filesystem, not PackageManager. getInstalledApplications()
        // only sees packages visible to this app and for the current user, so on
        // devices with restricted package visibility /data/data ended up showing
        // just a few directories even though root could see every app dir. Names
        // found here are also passed to stat, so stale app dirs survive.
        try {
            ShellResult found = rm.executeFs("find " + ShellQuote.escapeShellArg(base)
                    + " -mindepth 1 -maxdepth 1 -print", 30);
            if (found != null && found.isSuccess() && found.output() != null) {
                for (String line : found.output().split("\\r?\\n")) {
                    String full = line.trim();
                    if (full.isEmpty()) continue;
                    String name = full.substring(full.lastIndexOf('/') + 1);
                    if (name.isEmpty() || name.equals(".") || name.equals("..")) continue;
                    pkgs.add(name);
                }
            }
        } catch (Exception ignored) {
        }
        // Only if the shell cannot enumerate the directory at all, fall back to
        // the installed package list (it is still better than nothing).
        if (pkgs.isEmpty()) {
            try {
                List<ApplicationInfo> apps =
                        rm.context.getPackageManager().getInstalledApplications(0);
                if (apps != null) {
                    for (ApplicationInfo app : apps) {
                        if (app != null && PackageGuards.isPackageNameValid(app.packageName)) pkgs.add(app.packageName);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (pkgs.isEmpty()) return null;
        List<File> out = new ArrayList<>();
        for (int i = 0; i < pkgs.size(); i += 150) {
            int end = Math.min(i + 150, pkgs.size());
            StringBuilder script = new StringBuilder("for p in");
            for (int j = i; j < end; j++) {
                script.append(" ").append(ShellQuote.escapeShellArg(base + "/" + pkgs.get(j)));
            }
            script.append("; do [ -e \"$p\" ] || [ -L \"$p\" ] || continue; ");
            script.append("if s=$(stat -c '%n\037%F\037%s\037%Y\037%a' \"$p\" 2>/dev/null); then :; ");
            script.append("else s=$(printf '%s\037unknown\0370\0370\037' \"$p\"); fi; ");
            script.append("if [ -d \"$p\" ]; then printf '%s\0371\\n' \"$s\"; ");
            script.append("else printf '%s\0370\\n' \"$s\"; fi; done");
            try {
                ShellResult r = rm.executeFs(script.toString(), 30);
                if (r.isSuccess() && r.output() != null) parseStatLines(out, r.output(), base);
            } catch (Exception ignored) {
            }
        }
        return out.toArray(new File[0]);
    }

    private void parseStatLines(List<File> files, String output, String fallbackParent) {
        for (String line : output.split("\\r?\\n")) {
            if (line.trim().isEmpty()) continue;
            String[] parts = line.split("\037", -1);
            if (parts.length < 6) continue;
            String full = parts[0];
            String name = full;
            String parent = fallbackParent;
            int slash = full.lastIndexOf('/');
            if (slash >= 0) {
                if (slash + 1 < full.length()) name = full.substring(slash + 1);
                parent = full.substring(0, slash);
            }
            if (name.isEmpty() || name.equals(".") || name.equals("..")) continue;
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
            String mode = parts[4].trim();
            boolean dir = "1".equals(parts[5].trim());
            files.add(new RootFile(parent, name,
                    true, dir, !dir,
                    dir ? 0L : Math.max(0L, size), mtime,
                    mode.isEmpty() ? null : mode));
        }
    }

    public File[] listRootFilesPortable(String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !rm.isRootUsable()) return null;
        String cleanPath = (dirPath.endsWith("/") && dirPath.length() > 1)
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        String cleanArg = ShellQuote.escapeShellArg(cleanPath);
        String listTarget = cleanPath.endsWith("/") ? cleanPath : cleanPath + "/";
        String prefix = "[ -d " + cleanArg + " ] || exit 2; ";
        ShellResult result = rm.executeFs(prefix + "ls -1ALp -- " + ShellQuote.escapeShellArg(listTarget) + " 2>/dev/null", 30);
        if (result != null && result.exitCode() == 2) return null;
        if (result == null || !result.isSuccess() || result.output() == null || result.output().trim().isEmpty()) {
            result = rm.executeFs(prefix + "ls -1Ap -- " + ShellQuote.escapeShellArg(listTarget) + " 2>/dev/null", 30);
        }
        if (result == null || !result.isSuccess() || result.output() == null) return null;
        List<File> files = new ArrayList<>();
        for (String line : result.output().split("\\r?\\n")) {
            if (line.isEmpty()) continue;
            boolean dir = line.endsWith("/");
            String name = dir ? line.substring(0, line.length() - 1) : line;
            int slash = name.lastIndexOf('/');
            if (slash >= 0) name = name.substring(slash + 1);
            if (name.isEmpty() || name.equals(".") || name.equals("..")) continue;
            files.add(new RootFile(cleanPath, name, true, dir, !dir, 0L, 0L, null));
        }
        return files.toArray(new File[0]);
    }

    public File[] listRootFilesDetailed(String dirPath) {
        if (dirPath == null || dirPath.isEmpty()) return null;
        String cleanPath = (dirPath.endsWith("/") && dirPath.length() > 1)
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        String script = "d=" + ShellQuote.escapeShellArg(cleanPath) + "; "
                + "[ -d \"$d\" ] || exit 2; "
                + "for f in \"$d\"/* \"$d\"/.*; do "
                + "[ -e \"$f\" ] || [ -L \"$f\" ] || continue; "
                + "case \"$f\" in \"$d/..\"|\"$d/.\") continue;; esac; "
                + "if s=$(stat -c '%n\037%F\037%s\037%Y\037%a' \"$f\" 2>/dev/null); then :; "
                + "else s=$(printf '%s\037unknown\0370\0370\037' \"$f\"); fi; "
                + "if [ -d \"$f\" ] || [ -d \"$f\"/ ]; then printf '%s\0371\\n' \"$s\"; "
                + "else printf '%s\0370\\n' \"$s\"; fi; "
                + "done";
        ShellResult result = rm.executeFs(script, 30);
        if (!result.isSuccess() || result.output() == null) return null;
        List<File> files = new ArrayList<>();
        parseStatLines(files, result.output(), cleanPath);
        return files.toArray(new File[0]);
    }
}
