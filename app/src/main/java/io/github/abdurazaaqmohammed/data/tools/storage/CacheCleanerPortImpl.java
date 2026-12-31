package io.github.abdurazaaqmohammed.data.tools.storage;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.tools.storage.AppCacheEntry;
import io.github.abdurazaaqmohammed.domain.tools.storage.AppCacheListResult;
import io.github.abdurazaaqmohammed.domain.tools.storage.CacheClearResult;
import io.github.abdurazaaqmohammed.domain.tools.storage.CacheCleanerPort;
import io.github.abdurazaaqmohammed.domain.privilege.RootShellPort;
import io.github.abdurazaaqmohammed.domain.privilege.RootStatePort;
import io.github.abdurazaaqmohammed.domain.privilege.ShellRunResult;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/** Cache parameters, cache size queries, and privileged path cleanup adapter. */
public final class CacheCleanerPortImpl implements CacheCleanerPort {
    private static final String PREF_CLEAR_MODE = "cache_clear_mode";
    private static final String DU_COMMAND =
            "du -sk /data/data/*/cache /data/data/*/code_cache /data/user_de/*/*/cache "
                    + "/data/user_de/*/*/code_cache /data/media/*/Android/data/*/cache 2>/dev/null";

    private final Context appContext;
    private final RootStatePort state;
    private final RootShellPort shell;

    public CacheCleanerPortImpl(android.content.Context context, RootStatePort state,
                                RootShellPort shell) {
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
        this.state = state;
        this.shell = shell;
    }

    @Override
    public int getClearMode() {
        try {
            return PreferenceManager.getDefaultSharedPreferences(appContext).getInt(PREF_CLEAR_MODE, 0);
        } catch (Exception ignored) {
            return 0;
        }
    }

    @Override
    public void setClearMode(int mode) {
        PreferenceManager.getDefaultSharedPreferences(appContext)
                .edit().putInt(PREF_CLEAR_MODE, mode).apply();
    }

    private static String[] cacheDirArray(String packageName) {
        return new String[]{
                "/data/data/" + packageName + "/cache",
                "/data/data/" + packageName + "/code_cache",
                "/data/user_de/0/" + packageName + "/cache",
                "/data/media/0/Android/data/" + packageName + "/cache"
        };
    }

    @Override
    public List<String> cacheDirsForPackage(String packageName) {
        List<String> out = new ArrayList<>();
        if (packageName == null || packageName.isEmpty()) return out;
        for (String dir : cacheDirArray(packageName)) out.add(dir);
        return out;
    }

    @Override
    public Map<String, Long> parseCacheDuOutput(String output, long factor) {
        Map<String, Long> out = new LinkedHashMap<>();
        if (output == null || output.isEmpty()) return out;
        for (String line : output.split("\n")) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            int tab = t.indexOf('\t');
            if (tab <= 0) tab = t.indexOf(' ');
            if (tab <= 0) continue;
            try {
                long size = Long.parseLong(t.substring(0, tab).trim()) * factor;
                String path = t.substring(tab).trim();
                String pkg = null;
                if (path.startsWith("/data/data/")) {
                    String rest = path.substring("/data/data/".length());
                    int slash = rest.indexOf('/');
                    if (slash > 0) pkg = rest.substring(0, slash);
                } else if (path.startsWith("/data/user_de/") || path.startsWith("/data/user/")) {
                    String rest = path.substring(path.startsWith("/data/user_de/")
                            ? "/data/user_de/".length() : "/data/user/".length());
                    int s1 = rest.indexOf('/');
                    if (s1 > 0) {
                        String rest2 = rest.substring(s1 + 1);
                        int s2 = rest2.indexOf('/');
                        if (s2 > 0) pkg = rest2.substring(0, s2);
                    }
                } else if (path.contains("/Android/data/")) {
                    String rest = path.substring(path.indexOf("/Android/data/") + "/Android/data/".length());
                    int slash = rest.indexOf('/');
                    if (slash > 0) pkg = rest.substring(0, slash);
                }
                if (pkg != null && !pkg.isEmpty()) {
                    Long prev = out.get(pkg);
                    out.put(pkg, (prev == null ? 0L : prev) + size);
                }
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    @Override
    public boolean isRootReady() {
        return state.rootShellReady();
    }

    @Override
    public boolean hasUsageAccess() {
        return state.usageAccessGranted();
    }

    @Override
    public Map<String, Long> readRootCacheSizes() {
        try {
            ShellRunResult r = shell.executeFs(DU_COMMAND, 60);
            if (r != null && r.isSuccess() && r.output() != null && !r.output().trim().isEmpty()) {
                return parseCacheDuOutput(r.output(), 1024L);
            }
        } catch (Exception ignored) {
        }
        return new LinkedHashMap<>();
    }

    @TargetApi(26)
    private long queryCacheBytes(ApplicationInfo app) {
        try {
            android.app.usage.StorageStatsManager stats = (android.app.usage.StorageStatsManager)
                    appContext.getSystemService(Context.STORAGE_STATS_SERVICE);
            android.os.storage.StorageManager sm =
                    (android.os.storage.StorageManager) appContext.getSystemService(Context.STORAGE_SERVICE);
            if (stats == null || sm == null) return -1L;
            return stats.queryStatsForPackage(sm.getUuidForPath(new File(app.sourceDir)),
                    app.packageName, android.os.Process.myUserHandle()).getCacheBytes();
        } catch (Exception e) {
            return -1L;
        }
    }

    @Override
    public AppCacheListResult listAppCaches() {
        List<AppCacheEntry> rows = new ArrayList<>();
        boolean rootReady = isRootReady();
        Map<String, Long> rootSizes = rootReady ? readRootCacheSizes() : new LinkedHashMap<String, Long>();
        boolean statsSupported = Build.VERSION.SDK_INT >= 26;
        boolean usageAccess = state.usageAccessGranted();
        boolean statsReady = statsSupported && usageAccess;
        PackageManager pm = appContext.getPackageManager();
        List<ApplicationInfo> apps;
        try {
            apps = pm.getInstalledApplications(0);
        } catch (Exception e) {
            apps = new ArrayList<>();
        }
        if (apps != null) {
            for (ApplicationInfo app : apps) {
                if (app == null || app.packageName == null) continue;
                long cache = -1L;
                if (statsReady) {
                    cache = queryCacheBytes(app);
                } else if (rootSizes.containsKey(app.packageName)) {
                    Long size = rootSizes.get(app.packageName);
                    cache = size == null ? -1L : size;
                }
                if (cache < 0L) continue;
                if (cache == 0L && !statsReady) continue;
                String label;
                try {
                    label = String.valueOf(pm.getApplicationLabel(app));
                } catch (Exception e) {
                    label = app.packageName;
                }
                rows.add(new AppCacheEntry(app.packageName, label, cache));
            }
        }
        rows.sort((a, b) -> Long.compare(b.cacheBytes, a.cacheBytes));
        return new AppCacheListResult(rows, rootReady, usageAccess, statsReady, statsSupported);
    }

    @Override
    public CacheClearResult clearCaches(List<String> packageNames) {
        List<String> targets = new ArrayList<>();
        if (packageNames != null) {
            for (String pkg : packageNames) {
                if (pkg != null && !pkg.isEmpty()) targets.add(pkg);
            }
        }
        int ok = 0;
        List<String> failures = new ArrayList<>();
        String firstError = "";
        for (String pkg : targets) {
            try {
                String[] dirs = cacheDirArray(pkg);
                StringBuilder script = new StringBuilder("rm -rf");
                for (String dir : dirs) {
                    script.append(' ').append(ShellQuote.escapeShellArg(dir));
                }
                script.append(" 2>/dev/null; ec=$?; ");
                for (String dir : dirs) {
                    script.append("if [ -e ").append(ShellQuote.escapeShellArg(dir)).append(" ] || [ -L ")
                            .append(ShellQuote.escapeShellArg(dir)).append(" ]; then echo LEFT: ")
                            .append(ShellQuote.escapeShellArg(dir)).append("; fi; ");
                }
                script.append("echo RM_EXIT=$ec");
                ShellRunResult r = shell.executeFs(script.toString(), 60);
                boolean clearedOk = r != null && r.isSuccess() && r.output() != null
                        && r.output().contains("RM_EXIT=0") && !r.output().contains("LEFT:");
                if (clearedOk) {
                    ok++;
                } else {
                    failures.add(pkg);
                    if (firstError.isEmpty()) {
                        String err = r == null || r.error() == null ? "" : r.error().trim();
                        if (err.isEmpty() && r != null && r.output() != null) err = r.output().trim();
                        if (!err.isEmpty()) firstError = err.length() > 300 ? err.substring(0, 300) : err;
                    }
                }
            } catch (Exception e) {
                failures.add(pkg);
                if (firstError.isEmpty() && e.getMessage() != null) firstError = e.getMessage();
            }
        }
        try {
            shell.execute("pm trim-caches 9223372036854775807", 90);
        } catch (Exception ignored) {
        }
        if (!failures.isEmpty()) {
            try {
                ShellRunResult diag = shell.executeFs(
                        "id; ls -ld " + ShellQuote.escapeShellArg("/data/data/" + failures.get(0) + "/cache") + " 2>&1", 15);
                String extra = diag == null || diag.output() == null ? "" : diag.output().trim();
                String derr = diag == null || diag.error() == null ? "" : diag.error().trim();
                if (!derr.isEmpty()) extra = (extra + " " + derr).trim();
                if (!extra.isEmpty()) firstError = (firstError + "\n" + extra).trim();
            } catch (Exception ignored) {
            }
        }
        return new CacheClearResult(ok, targets.size(), failures, firstError);
    }

    @Override
    public boolean emptyPackageCacheDirs(String packageName) {
        if (packageName == null || packageName.isEmpty()) return false;
        try {
            StringBuilder script = new StringBuilder("rm -rf");
            for (String dir : cacheDirArray(packageName)) {
                script.append(' ').append(ShellQuote.escapeShellArg(dir));
            }
            script.append(" 2>/dev/null; ec=$?; echo RM_EXIT=$ec");
            ShellRunResult r = shell.executeFs(script.toString(), 60);
            return r != null && r.isSuccess() && r.output() != null && r.output().contains("RM_EXIT=0");
        } catch (Exception ignored) {
            return false;
        }
    }
}
