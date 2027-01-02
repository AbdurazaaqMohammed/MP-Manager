package io.github.abdu.privilege.internal;

import android.content.pm.ApplicationInfo;

import io.github.abdu.domain.tools.shell.RootShellRules;
import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.text.PackageGuards;
import io.github.abdu.util.text.ShellQuote;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

// RootManager root directory listing strategies and parsers. Bodies move verbatim from RootManager.
public final class RootDirListingOps {

    private RootDirListingOps() {
    }

    public static File[] listRootFilesWithStat(RootManager host, String dirPath) {
        File[] cached = RootListCacheOps.cachedList(host, dirPath);
        if (cached != null) return cached;
        File[] fresh = listRootFilesFresh(host, dirPath);
        RootListCacheOps.putCachedList(host, dirPath, fresh);
        return fresh == null ? null : fresh.clone();
    }

    public static File[] listRootFilesFresh(RootManager host, String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !RootAccessOps.isRootUsable(host)) return null;
        String actual = RootFsInfoOps.emulatedAlias(host, dirPath);
        boolean remappedAlias = !actual.equals(dirPath);
        File[] nativeFiles = NativeRootManager.listDir(host.context, actual);
        if (!isAppDataDir(host, actual)) {
            if (nativeFiles != null) {
                return remappedAlias ? remapParent(host, nativeFiles, dirPath) : nativeFiles;
            }
            File[] primary = listRootFilesLsLong(host, actual);
            if (primary != null) return remapParent(host, primary, dirPath);
            // Only fall back when listing actually failed (null), never for valid empty folders.
            File[] detailed = listRootFilesDetailed(host, actual);
            if (detailed != null) return remapParent(host, detailed, dirPath);
            File[] portable = listRootFilesPortable(host, actual);
            return portable != null ? remapParent(host, portable, dirPath) : null;
        }
        // The real directory listing is authoritative no matter how small it is.
        File[] primary = nativeFiles != null ? nativeFiles : listRootFilesLsLong(host, actual);
        if (primary != null && primary.length > 0) {
            return (nativeFiles != null && !remappedAlias) ? primary : remapParent(host, primary, dirPath);
        }
        File[] explicit = listAppDataDirsExplicit(host, actual);
        File[] merged = unionRootFiles(host, primary, explicit);
        if (merged != null && merged.length > 0) return remapParent(host, merged, dirPath);
        File[] detailed = listRootFilesDetailed(host, actual);
        if (detailed != null) return remapParent(host, detailed, dirPath);
        File[] portable = listRootFilesPortable(host, actual);
        return remapParent(host, unionRootFiles(host, merged, portable), dirPath);
    }

    public static File[] remapParent(RootManager host, File[] files, String newParent) {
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

    public static File[] listRootFilesLsLong(RootManager host, String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !RootAccessOps.isRootUsable(host)) return null;
        String cleanPath = (dirPath.endsWith("/") && dirPath.length() > 1)
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        ShellResult result = RootExecOps.executeFs(host, LsListingSupport.buildSingleCallLsCommand(cleanPath), 15);
        if (!result.isSuccess() || result.output() == null) return null;
        return LsListingSupport.parseLsWithLinksOutput(cleanPath, result.output(), false);
    }

    public static long parseLsTime(RootManager host, String month, String day, String time) {
        try {
            boolean hasYear = time.matches("\\d{4}");
            String pattern = hasYear ? "MMM d yyyy" : "MMM d HH:mm";
            SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
            format.setLenient(false);
            if (!hasYear) {
                Calendar now = Calendar.getInstance();
                format.setCalendar(now);
            }
            return format.parse(month + " " + day + " " + time).getTime();
        } catch (Exception ignored) {
            return 0L;
        }
    }

    public static long parseLsDateTime(RootManager host, String date, String time) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(date + " " + time).getTime();
        } catch (Exception ignored) {
            return 0L;
        }
    }

    /**
     * Parses the date field of an {@code ls -l} line. Toybox prints several
     * shapes depending on the file's age and build, and the previous parser
     * only understood two of them, so every line in the {@code MM-DD HH:MM}
     * form was discarded - which silently emptied a listing and dropped the
     * whole folder onto the metadata-less fallback.
     */
    public static long parseLsDateTimeFlexible(RootManager host, String dateTime) {
        if (dateTime == null) return 0L;
        String value = dateTime.trim();
        try {
            if (value.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                String[] p = value.split("\\s+", 2);
                String date = p[0];
                String time = p.length > 1 ? p[1] : null;
                if (time != null && time.matches("\\d{4}")) time = null;
                if (time == null) return new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date).getTime();
                return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                        .parse(date + " " + time).getTime();
            }
            if (value.matches("\\d{2}-\\d{2}-\\d{4}")) {
                return new SimpleDateFormat("MM-dd-yyyy", Locale.US).parse(value).getTime();
            }
            if (value.matches("\\d{2}-\\d{2}.*")) {
                String[] p = value.split("\\s+", 2);
                if (p.length == 2 && p[1].matches("\\d{2}:\\d{2}")) {
                    // toybox only omits the year for files in the current year.
                    return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                            .parse(Calendar.getInstance().get(Calendar.YEAR) + "-" + p[0] + " " + p[1])
                            .getTime();
                }
                if (p.length == 2 && p[1].matches("\\d{4}")) {
                    return new SimpleDateFormat("MM-dd-yyyy", Locale.US)
                            .parse(p[0] + "-" + p[1]).getTime();
                }
                return 0L;
            }
            String[] p = value.split("\\s+", 3);
            if (p.length == 3) {
                long t = parseLsTime(host, p[0], p[1], p[2]);
                if (t > 0 && !p[2].matches("\\d{4}")) {
                    // "Jan  1 09:30" omits the year. DateFormat.parse clears the
                    // calendar, so the result lands in 1900; re-anchor it to the
                    // current year (backing off one if that would be in future).
                    Calendar parsed = Calendar.getInstance();
                    parsed.setTimeInMillis(t);
                    Calendar c = Calendar.getInstance();
                    c.clear();
                    c.set(Calendar.YEAR, Calendar.getInstance().get(Calendar.YEAR));
                    c.set(Calendar.MONTH, parsed.get(Calendar.MONTH));
                    c.set(Calendar.DAY_OF_MONTH, parsed.get(Calendar.DAY_OF_MONTH));
                    c.set(Calendar.HOUR_OF_DAY, parsed.get(Calendar.HOUR_OF_DAY));
                    c.set(Calendar.MINUTE, parsed.get(Calendar.MINUTE));
                    c.set(Calendar.SECOND, 0);
                    if (c.getTimeInMillis() > System.currentTimeMillis() + 86400000L) {
                        c.add(Calendar.YEAR, -1);
                    }
                    t = c.getTimeInMillis();
                }
                return t;
            }
        } catch (Exception ignored) {
        }
        return 0L;
    }

    public static boolean isAppDataDir(RootManager host, String dirPath) {
        return RootShellRules.defaultInstance.isAppDataDir(dirPath);
    }

    public static File[] unionRootFiles(RootManager host, File[] a, File[] b) {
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

    public static File[] listAppDataDirsExplicit(RootManager host, String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !RootAccessOps.isRootUsable(host)) return null;
        String base = dirPath.endsWith("/") && dirPath.length() > 1
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        List<String> pkgs = new ArrayList<>();
        // Enumerate the filesystem, not PackageManager. getInstalledApplications()
        // only sees packages visible to this app and for the current user, so on
        // devices with restricted package visibility /data/data ended up showing
        // just a few directories even though root could see every app dir. Names
        // found here are also passed to stat, so stale app dirs survive.
        try {
            ShellResult found = RootExecOps.executeFs(host, "find " + ShellQuote.escapeShellArg(base)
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
                        host.context.getPackageManager().getInstalledApplications(0);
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
                ShellResult r = RootExecOps.executeFs(host, script.toString(), 30);
                if (r.isSuccess() && r.output() != null) parseStatLines(host, out, r.output(), base);
            } catch (Exception ignored) {
            }
        }
        return out.toArray(new File[0]);
    }

    public static void parseStatLines(RootManager host, List<File> files, String output, String fallbackParent) {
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

    public static File[] listRootFilesPortable(RootManager host, String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !RootAccessOps.isRootUsable(host)) return null;
        String cleanPath = (dirPath.endsWith("/") && dirPath.length() > 1)
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        String cleanArg = ShellQuote.escapeShellArg(cleanPath);
        String listTarget = cleanPath.endsWith("/") ? cleanPath : cleanPath + "/";
        String prefix = "[ -d " + cleanArg + " ] || exit 2; ";
        ShellResult result = RootExecOps.executeFs(host, prefix + "ls -1ALp -- " + ShellQuote.escapeShellArg(listTarget) + " 2>/dev/null", 30);
        if (result != null && result.exitCode() == 2) return null;
        if (result == null || !result.isSuccess() || result.output() == null || result.output().trim().isEmpty()) {
            result = RootExecOps.executeFs(host, prefix + "ls -1Ap -- " + ShellQuote.escapeShellArg(listTarget) + " 2>/dev/null", 30);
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

    public static File[] listRootFilesDetailed(RootManager host, String dirPath) {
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
        ShellResult result = RootExecOps.executeFs(host, script, 30);
        if (!result.isSuccess() || result.output() == null) return null;
        List<File> files = new ArrayList<>();
        parseStatLines(host, files, result.output(), cleanPath);
        return files.toArray(new File[0]);
    }
}
