package io.github.abdurazaaqmohammed.data.apk.extract;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.data.model.AppInfo;
import io.github.abdurazaaqmohammed.data.prefs.ExtractorCache;
import io.github.abdurazaaqmohammed.domain.apk.extract.AppDetailItemInfo;
import io.github.abdurazaaqmohammed.domain.apk.extract.CachedPackageSnapshot;
import io.github.abdurazaaqmohammed.domain.apk.extract.InstallPackageInfo;
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageDetails;
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageInstallQueryPort;
import io.github.abdurazaaqmohammed.feature.apk.AppDetailsConfig;
import io.github.abdurazaaqmohammed.feature.apk.ApkInfoUtil;
import io.github.abdurazaaqmohammed.feature.apk.AppReinstaller;
import io.github.abdurazaaqmohammed.feature.apk.InstallPackage;
import io.github.abdurazaaqmohammed.feature.apk.InstallPackageScanner;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.util.text.DateFormatUtil;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;

/** Data adapter for package discovery, metadata, preferences, and package operations. */
public final class PackageInstallQueryImpl implements PackageInstallQueryPort {

    private static final String FILE_PROVIDER_AUTHORITY =
            "io.github.abdurazaaqmohammed.MPManager.provider";

    private final Context appContext;

    public PackageInstallQueryImpl(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    // ---- Install package discovery ----

    @Override
    public List<InstallPackageInfo> scanInstallPackages() {
        List<InstallPackage> found = InstallPackageScanner.scan();
        List<InstallPackageInfo> out = new ArrayList<>(found != null ? found.size() : 0);
        if (found != null) {
            for (InstallPackage p : found) {
                if (p == null) continue;
                InstallPackageInfo.Format format = p.format != null
                        ? InstallPackageInfo.Format.valueOf(p.format.name()) : null;
                out.add(new InstallPackageInfo(p.file, format));
            }
        }
        return out;
    }

    @Override
    public InstallPackageInfo.Format detectPackageFormat(String fileName) {
        InstallPackage.Format format = InstallPackageScanner.detectFormat(fileName);
        return format != null ? InstallPackageInfo.Format.valueOf(format.name()) : null;
    }

    @Override
    public File findBaseSplitApk(List<File> apkFiles) {
        if (apkFiles == null || apkFiles.isEmpty()) return null;
        for (File f : apkFiles) {
            if (f == null) continue;
            String name = f.getName().toLowerCase(Locale.ROOT);
            if (name.equals("base.apk") || name.equals("master.apk") || name.equals("main.apk")
                    || name.startsWith("base-master") || name.startsWith("base_master")
                    || name.startsWith("base.") || name.equals("standalone.apk")) {
                return f;
            }
        }
        File largest = apkFiles.get(0);
        for (File f : apkFiles) {
            if (f != null && (largest == null || f.length() > largest.length())) largest = f;
        }
        return largest;
    }

    @Override
    public Map<String, File> nameSplits(List<File> apkFiles) {
        Map<String, File> named = new LinkedHashMap<>();
        Set<String> used = new HashSet<>();
        int fallback = 0;
        if (apkFiles == null) return named;
        for (File apkFile : apkFiles) {
            if (apkFile == null) continue;
            String name = null;
            try {
                name = apkFile.getName();
            } catch (Exception ignored) {
            }
            if (name == null || name.isEmpty() || !name.toLowerCase(Locale.ROOT).endsWith(".apk")
                    || !used.add(name)) {
                name = "split_" + fallback++;
                while (!used.add(name)) name = "split_" + fallback++;
            }
            named.put(name, apkFile);
        }
        return named;
    }

    @Override
    public List<File> listSiblingApks(File baseApk) {
        List<File> out = new ArrayList<>();
        if (baseApk == null || baseApk.getParentFile() == null) return out;
        File[] files = baseApk.getParentFile().listFiles();
        if (files == null) return out;
        for (File f : files) {
            if (f != null && f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) out.add(f);
        }
        return out;
    }

    // ---- Package and archive metadata ----

    @Override
    public String getPackageNameForArchive(File apkFile) {
        if (apkFile == null || appContext == null) return null;
        try {
            PackageInfo info = appContext.getPackageManager()
                    .getPackageArchiveInfo(apkFile.getAbsolutePath(), 0);
            return info != null ? info.packageName : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public String getArchiveLabel(File apkFile) {
        if (apkFile == null || appContext == null) return null;
        try {
            PackageManager pm = appContext.getPackageManager();
            String path = apkFile.getAbsolutePath();
            PackageInfo info = pm.getPackageArchiveInfo(path, 0);
            if (info != null && info.applicationInfo != null) {
                info.applicationInfo.sourceDir = path;
                info.applicationInfo.publicSourceDir = path;
                CharSequence label = info.applicationInfo.loadLabel(pm);
                if (label != null && label.length() > 0) return label.toString();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    @Override
    public String getArchiveDisplayName(File apkFile) {
        if (apkFile == null) return "APK";
        String label = getArchiveLabel(apkFile);
        return label != null ? label : apkFile.getName();
    }

    @Override
    public List<String> getPackageActivities(String packageName) {
        List<String> out = new ArrayList<>();
        if (packageName == null || appContext == null) return out;
        try {
            PackageManager pm = appContext.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES);
            if (pi != null && pi.activities != null) {
                for (ActivityInfo info : pi.activities) {
                    if (info != null && info.name != null) out.add(info.name);
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    @Override
    public String getAndroidVersionName(int sdk) {
        return ApkInfoUtil.getAndroidVersionName(sdk);
    }

    @Override
    public String getInstallerDisplayName(String installerPackage) {
        if (installerPackage == null || installerPackage.isEmpty() || appContext == null) {
            return installerPackage;
        }
        try {
            PackageManager pm = appContext.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(installerPackage, 0);
            CharSequence label = info == null ? null : pm.getApplicationLabel(info);
            if (label != null && !label.toString().equals(installerPackage)) {
                return label + " (" + installerPackage + ")";
            }
        } catch (Exception ignored) {
        }
        return installerPackage;
    }

    @Override
    public boolean isPackageInstalled(String packageName) {
        return packageName != null && appContext != null && ApkInfoUtil.isInstalled(appContext, packageName);
    }

    @Override
    public String formatDate(long millis, String pattern) {
        return DateFormatUtil.formatDate(millis, pattern);
    }

    // ---- Installed packages and detail snapshots ----

    @Override
    public List<PackageDetails> loadInstalledPackages(int sortMode) {
        return loadInstalledPackages(sortMode, getHiddenDetailKeys());
    }

    @Override
    public List<PackageDetails> loadInstalledPackages(int sortMode, Set<String> hiddenDetailIds) {
        return loadInstalledPackages(sortMode, hiddenDetailIds, null);
    }

    @Override
    public List<PackageDetails> loadInstalledPackages(
            int sortMode, Set<String> hiddenDetailIds, List<PackageInfo> preloaded) {
        Set<String> hidden = hiddenDetailIds != null ? hiddenDetailIds : getHiddenDetailKeys();
        List<PackageDetails> out = new ArrayList<>();
        if (appContext == null) return out;
        PackageManager pm = appContext.getPackageManager();
        final List<PackageInfo> installed;
        if (preloaded != null) {
            installed = preloaded;
        } else {
            try {
                installed = pm.getInstalledPackages(0);
            } catch (Exception e) {
                return out;
            }
        }
        if (installed == null || installed.isEmpty()) return out;
        final boolean needSize = !hidden.contains("detail:apk_size");
        final boolean needDataDir = !hidden.contains("detail:data_dir") || !hidden.contains("action:open_data_dir");
        final boolean needExtDataDir = !hidden.contains("detail:ext_data") || !hidden.contains("action:open_ext_data_dir");
        // Installer metadata (getInstallSourceInfo) is slow Binder IPC and never affects sort order;
        // leave it to fillMissingPackageDetails / AppDetailsDialog so Extract opens promptly.

        final int total = installed.size();
        final PackageDetails[] slots = new PackageDetails[total];
        final int threads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1));
        if (total < 32 || threads <= 1) {
            fillPackageSlice(pm, installed, 0, total, needSize, needDataDir, needExtDataDir, slots);
        } else {
            java.util.concurrent.ExecutorService pool =
                    io.github.abdurazaaqmohammed.util.misc.AppExecutors.fixedWorkerPool(threads);
            try {
                int chunk = (total + threads - 1) / threads;
                List<java.util.concurrent.Future<?>> futures = new ArrayList<>(threads);
                for (int start = 0; start < total; start += chunk) {
                    final int s = start;
                    final int e = Math.min(total, start + chunk);
                    futures.add(pool.submit(() ->
                            fillPackageSlice(pm, installed, s, e, needSize, needDataDir, needExtDataDir, slots)));
                }
                for (java.util.concurrent.Future<?> f : futures) {
                    try {
                        f.get();
                    } catch (Exception ignored) {
                    }
                }
            } finally {
                pool.shutdownNow();
            }
        }
        for (PackageDetails d : slots) {
            if (d != null) out.add(d);
        }
        sortPackages(out, sortMode);
        return out;
    }

    private static void fillPackageSlice(
            PackageManager pm,
            List<PackageInfo> installed,
            int start,
            int end,
            boolean needSize,
            boolean needDataDir,
            boolean needExtDataDir,
            PackageDetails[] slots) {
        for (int i = start; i < end; i++) {
            PackageInfo app = installed.get(i);
            if (app == null || app.applicationInfo == null) continue;
            try {
                ApplicationInfo appInfo = app.applicationInfo;
                String label;
                try {
                    label = appInfo.loadLabel(pm).toString();
                } catch (Exception e) {
                    label = app.packageName;
                }
                PackageDetails d = new PackageDetails(appInfo.sourceDir, label, app.packageName,
                        appInfo.enabled, LegacyUtils.aboveSdk20 && appInfo.splitSourceDirs != null,
                        app.versionName != null ? app.versionName : "", app.versionCode);
                d.firstInstall = app.firstInstallTime;
                d.lastUpdate = app.lastUpdateTime;
                d.targetSdk = appInfo.targetSdkVersion;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    try {
                        d.minSdk = appInfo.minSdkVersion;
                    } catch (Exception ignored) {
                        d.minSdk = -1;
                    }
                } else {
                    d.minSdk = -1;
                }

                if (needSize) {
                    try {
                        File base = new File(appInfo.sourceDir);
                        d.baseSize = base.length();
                        d.apkDir = base.getParent();
                        long totalSize = d.baseSize;
                        int splits = 0;
                        String[] splitDirs = appInfo.splitSourceDirs;
                        if (splitDirs != null) {
                            for (String sp : splitDirs) {
                                try {
                                    totalSize += new File(sp).length();
                                    splits++;
                                } catch (Exception ignored) {
                                }
                            }
                        }
                        d.totalSize = totalSize;
                        d.splitCount = splits;
                    } catch (Exception ignored) {
                    }
                } else {
                    try {
                        d.apkDir = new File(appInfo.sourceDir).getParent();
                    } catch (Exception ignored) {
                    }
                }
                if (needDataDir) {
                    try {
                        d.dataDir = appInfo.dataDir;
                    } catch (Exception ignored) {
                    }
                }
                if (needExtDataDir) {
                    try {
                        d.extDataDir = externalDataDir(d.packageName);
                    } catch (Exception ignored) {
                    }
                }
                slots[i] = d;
            } catch (Exception ignored) {
            }
        }
    }

    private static void sortPackages(List<PackageDetails> list, int sortMode) {
        Collections.sort(list, new Comparator<PackageDetails>() {
            @Override
            public int compare(PackageDetails a, PackageDetails b) {
                if (sortMode == 0) {
                    String n1 = a.name != null ? a.name.toLowerCase(Locale.ROOT) : "";
                    String n2 = b.name != null ? b.name.toLowerCase(Locale.ROOT) : "";
                    return n1.compareTo(n2);
                }
                long f1 = sortMode == 1 ? a.lastUpdate : a.firstInstall;
                long f2 = sortMode == 1 ? b.lastUpdate : b.firstInstall;
                return Long.compare(f2, f1);
            }
        });
    }

    private static String externalDataDir(String packageName) {
        return new File(Environment.getExternalStorageDirectory(), "Android/data/" + packageName)
                .getAbsolutePath();
    }

    private static InstallSource readInstallSource(PackageManager pm, String packageName) {
        InstallSource out = new InstallSource();
        try {
            String inst = null;
            String initiator = null;
            String origin = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    InstallSourceInfo si = pm.getInstallSourceInfo(packageName);
                    if (si != null) {
                        inst = si.getInstallingPackageName();
                        initiator = si.getInitiatingPackageName();
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            try {
                                int src = si.getPackageSource();
                                if (src == 1) origin = "Local file";
                                else if (src == 2) origin = "Downloaded file";
                                else if (src == 3) origin = "Other";
                            } catch (Exception ignored) {
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            if (inst == null) inst = pm.getInstallerPackageName(packageName);
            out.installer = inst;
            out.initiator = initiator;
            out.origin = origin;
        } catch (Exception ignored) {
        }
        return out;
    }

    private static final class InstallSource {
        String installer;
        String initiator;
        String origin;
    }

    @Override
    public void fillMissingPackageDetails(PackageDetails ai, Set<String> hiddenDetailIds) {
        if (ai == null || ai.packageName == null || appContext == null) return;
        Set<String> hidden = hiddenDetailIds != null ? hiddenDetailIds : getHiddenDetailKeys();
        PackageManager pm = appContext.getPackageManager();
        boolean needInstaller = (!hidden.contains("detail:installer") && ai.installer == null)
                || (!hidden.contains("detail:initiator") && ai.installInitiator == null)
                || (!hidden.contains("detail:origin") && ai.installOrigin == null);
        if (needInstaller) {
            InstallSource source = readInstallSource(pm, ai.packageName);
            ai.installer = source.installer;
            ai.installInitiator = source.initiator;
            ai.installOrigin = source.origin;
        }
        if ((!hidden.contains("detail:data_dir") || !hidden.contains("action:open_data_dir"))
                && ai.dataDir == null) {
            try {
                ai.dataDir = pm.getApplicationInfo(ai.packageName, 0).dataDir;
            } catch (Exception ignored) {
            }
        }
        if ((!hidden.contains("detail:ext_data") || !hidden.contains("action:open_ext_data_dir"))
                && ai.extDataDir == null) {
            ai.extDataDir = externalDataDir(ai.packageName);
        }
        if (!hidden.contains("detail:apk_size") && ai.totalSize <= 0 && ai.filePath != null) {
            try {
                File f = new File(ai.filePath);
                ai.baseSize = f.length();
                ai.totalSize = ai.baseSize;
                ai.apkDir = f.getParent();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public CachedPackageSnapshot loadCachedPackages(boolean system, String dateFormat) {
        try {
            ExtractorCache.Snapshot snapshot = ExtractorCache.load(appContext, system, dateFormat);
            if (snapshot == null) return null;
            List<PackageDetails> list = new ArrayList<>();
            if (snapshot.apps != null) {
                for (AppInfo ai : snapshot.apps) {
                    if (ai != null) list.add(toDetails(ai));
                }
            }
            return new CachedPackageSnapshot(snapshot.sortMode, list);
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public void saveCachedPackages(boolean system, int sortMode, List<PackageDetails> apps) {
        if (apps == null || appContext == null) return;
        List<AppInfo> rows = new ArrayList<>(apps.size());
        for (PackageDetails d : apps) {
            if (d != null) rows.add(toAppInfo(d));
        }
        try {
            ExtractorCache.save(appContext, system, sortMode, rows);
        } catch (Exception ignored) {
        }
    }

    private static PackageDetails toDetails(AppInfo ai) {
        PackageDetails d = new PackageDetails(ai.filePath, ai.name, ai.packageName, ai.enabled,
                ai.isSplit, ai.versionName, ai.getVersionCode());
        d.firstInstall = ai.firstInstall;
        d.lastUpdate = ai.lastUpdate;
        d.targetSdk = ai.targetSdk;
        d.minSdk = ai.minSdk;
        d.baseSize = ai.baseSize;
        d.totalSize = ai.totalSize;
        d.splitCount = ai.splitCount;
        d.apkDir = ai.apkDir;
        d.dataDir = ai.dataDir;
        d.extDataDir = ai.extDataDir;
        d.installer = ai.installer;
        d.installInitiator = ai.installInitiator;
        d.installOrigin = ai.installOrigin;
        d.sigType = ai.sigType;
        return d;
    }

    private static AppInfo toAppInfo(PackageDetails d) {
        AppInfo ai = new AppInfo(d.filePath, d.name, null, d.packageName, d.enabled, d.isSplit,
                "", "", (int) d.versionCode, d.versionName != null ? d.versionName : "");
        ai.firstInstall = d.firstInstall;
        ai.lastUpdate = d.lastUpdate;
        ai.targetSdk = d.targetSdk;
        ai.minSdk = d.minSdk;
        ai.baseSize = d.baseSize;
        ai.totalSize = d.totalSize;
        ai.splitCount = d.splitCount;
        ai.apkDir = d.apkDir;
        ai.dataDir = d.dataDir;
        ai.extDataDir = d.extDataDir;
        ai.installer = d.installer;
        ai.installInitiator = d.installInitiator;
        ai.installOrigin = d.installOrigin;
        return ai;
    }

    // ---- App details screen configuration ----

    @Override
    public List<AppDetailItemInfo> getDetailItems() {
        List<AppDetailItemInfo> out = new ArrayList<>();
        for (AppDetailsConfig.ConfigItem item : AppDetailsConfig.ALL_ITEMS) {
            AppDetailItemInfo.Category category = item.category == AppDetailsConfig.ItemCategory.DETAIL
                    ? AppDetailItemInfo.Category.DETAIL : AppDetailItemInfo.Category.ACTION;
            out.add(new AppDetailItemInfo(item.id, category, item.isExpandablePath,
                    AppDetailsConfig.DEFAULT_HIDDEN.contains(item.id), detailActionCode(item.id)));
        }
        return out;
    }

    @Override
    public int detailActionCode(String id) {
        if (id == null) return -1;
        switch (id) {
            case "action:extract":
                return 0;
            case "action:share":
                return 1;
            case "action:play_store":
                return 111;
            case "action:launch":
                return 100;
            case "action:app_info":
                return 101;
            case "action:uninstall":
                return 102;
            case "action:extract_icon":
                return 7;
            case "action:extract_res":
                return 2;
            case "action:extract_dex":
                return 3;
            case "action:extract_manifest":
                return 4;
            case "action:extract_base":
                return 5;
            case "action:extract_split":
                return 103;
            case "action:extract_libs":
                return 6;
            case "action:launch_activity":
                return 107;
            case "action:open_apk_dir":
                return 108;
            case "action:open_data_dir":
                return 109;
            case "action:open_ext_data_dir":
                return 110;
            case "action:clear_data":
                return 200;
            case "action:force_stop":
                return 201;
            case "action:enable_app":
                return 202;
            case "action:disable_app":
                return 203;
            case "action:uninstall_root":
                return 204;
            default:
                return -1;
        }
    }

    @Override
    public List<String> getDetailOrder() {
        return AppDetailsConfig.getOrder(appContext);
    }

    @Override
    public void setDetailOrder(List<String> order) {
        AppDetailsConfig.setOrder(appContext, order);
    }

    @Override
    public Set<String> getHiddenDetailKeys() {
        return AppDetailsConfig.getHiddenKeys(appContext);
    }

    @Override
    public void setHiddenDetailKeys(Set<String> hidden) {
        AppDetailsConfig.setHiddenKeys(appContext, hidden != null ? hidden : new HashSet<String>());
    }

    @Override
    public boolean isDetailHidden(String id) {
        return AppDetailsConfig.isHidden(appContext, id);
    }

    @Override
    public void toggleDetailHidden(String id) {
        AppDetailsConfig.toggleHidden(appContext, id);
    }

    @Override
    public Set<String> defaultHiddenDetailKeys() {
        return new HashSet<>(AppDetailsConfig.DEFAULT_HIDDEN);
    }

    // ---- System intents ----

    @Override
    public boolean installViaSystem(File file) {
        if (file == null || appContext == null) return false;
        try {
            Uri uri = Build.VERSION.SDK_INT < 24
                    ? Uri.fromFile(file)
                    : FileProvider.getUriForFile(appContext, FILE_PROVIDER_AUTHORITY, file);
            if (tryStartInstallIntent(uri) || tryStartViewIntent(uri)) return true;
            Uri alt = uri.toString().startsWith("content")
                    ? Uri.fromFile(file)
                    : FileProvider.getUriForFile(appContext, FILE_PROVIDER_AUTHORITY, file);
            return tryStartInstallIntent(alt) || tryStartViewIntent(alt);
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean tryStartInstallIntent(Uri uri) {
        try {
            Intent intent = new Intent(Intent.ACTION_INSTALL_PACKAGE)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .setData(uri);
            appContext.startActivity(intent);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean tryStartViewIntent(Uri uri) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                    .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            appContext.startActivity(intent);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean startSafe(Intent intent) {
        if (intent == null || appContext == null) return false;
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            appContext.startActivity(intent);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    public boolean launchApp(String packageName) {
        if (packageName == null || appContext == null) return false;
        Intent launch = appContext.getPackageManager().getLaunchIntentForPackage(packageName);
        return startSafe(launch);
    }

    @Override
    public boolean launchActivity(String packageName, String activityName) {
        if (packageName == null || activityName == null) return false;
        return startSafe(new Intent().setComponent(new ComponentName(packageName, activityName)));
    }

    @Override
    public boolean openPlayStore(String packageName) {
        if (packageName == null) return false;
        if (startSafe(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + packageName)))) {
            return true;
        }
        return startSafe(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=" + packageName)));
    }

    @Override
    public boolean openAppInfoSettings(String packageName) {
        if (packageName == null) return false;
        return startSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:" + packageName)));
    }

    @Override
    public boolean requestUninstall(String packageName) {
        if (packageName == null) return false;
        Intent intent = new Intent(Intent.ACTION_UNINSTALL_PACKAGE)
                .setData(Uri.parse("package:" + packageName));
        if (startSafe(intent)) return true;
        return startSafe(intent.setAction(Intent.ACTION_DELETE));
    }

    // ---- Privileged capabilities and operations ----

    @Override
    public boolean canSaveAppData() {
        return AppReinstaller.canSaveData(appContext);
    }

    @Override
    public boolean isRootActionAvailable() {
        try {
            return PrivilegeManager.Root.isRootMode(appContext)
                    && PrivilegeManager.Root.isRootAvailable(appContext);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public boolean isRootExtractorAvailable() {
        try {
            return PrivilegeManager.Root.isRootExtractorEnabled(appContext)
                    && PrivilegeManager.Root.isRootAvailable(appContext);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public boolean hasElevatedShell() {
        try {
            if (PrivilegeManager.Root.isRootMode(appContext)
                    && PrivilegeManager.Root.isRootAvailable(appContext)) return true;
            return PrivilegeManager.Root.isShizukuMode(appContext) && PrivilegeManager.Shizuku.ready();
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    public String backupAppData(String packageName) throws IOException {
        return AppReinstaller.backupDataOrThrow(appContext, packageName);
    }

    @Override
    public String readAppDataOwner(String packageName) {
        return AppReinstaller.readDataOwner(appContext, packageName);
    }

    @Override
    public void restoreAppData(String packageName, String archive, String owner) throws IOException {
        AppReinstaller.restoreDataOrThrow(appContext, packageName, archive, owner);
    }

    @Override
    public void deleteAppDataBackup(String archive) {
        AppReinstaller.deleteBackup(appContext, archive);
    }

    @Override
    public boolean uninstallAppSilently(String packageName) {
        if (packageName == null || appContext == null) return false;
        boolean done = false;
        try {
            if (PrivilegeManager.Root.isRootAvailable(appContext)) {
                ShellSession.ShellResult r = PrivilegeManager.Root.execute(appContext,
                        "pm uninstall " + ShellQuote.escapeShellArg(packageName), 120);
                String out = r.output();
                if (r.isSuccess() && out != null && out.toLowerCase(Locale.ROOT).contains("success")) {
                    done = true;
                } else {
                    ShellSession.ShellResult rUser0 = PrivilegeManager.Root.execute(appContext,
                            "pm uninstall --user 0 " + ShellQuote.escapeShellArg(packageName), 120);
                    String outUser0 = rUser0.output();
                    if (rUser0.isSuccess() && outUser0 != null
                            && outUser0.toLowerCase(Locale.ROOT).contains("success")) {
                        done = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (!done) {
            try {
                if (PrivilegeManager.shizuku().isGranted()) {
                    ShellSession.Result r = PrivilegeManager.shizuku().exec(
                            "pm uninstall --user 0 " + ShellQuote.escapeShellArg(packageName), 120);
                    if (r != null && r.success && r.stdout != null
                            && r.stdout.toLowerCase(Locale.ROOT).contains("success")) {
                        done = true;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return done;
    }

    @Override
    public void clearAppData(String packageName) throws IOException {
        PrivilegeManager.Root.clearAppData(appContext, packageName);
    }

    @Override
    public void forceStopApp(String packageName) throws IOException {
        PrivilegeManager.Root.forceStopApp(appContext, packageName);
    }

    @Override
    public void setAppEnabled(String packageName, boolean enabled) throws IOException {
        if (enabled) PrivilegeManager.Root.enableApp(appContext, packageName);
        else PrivilegeManager.Root.disableApp(appContext, packageName);
    }

    @Override
    public void uninstallRoot(String packageName) throws IOException {
        PrivilegeManager.Root.uninstallSilent(appContext, packageName);
    }

    @Override
    public void uninstallElevated(String packageName) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        if (PackageGuards.isCriticalPackage(packageName)) {
            throw new IOException("Blocked: refusing to uninstall critical system app: " + packageName);
        }
        if (PrivilegeManager.Root.isRootMode(appContext) && PrivilegeManager.Root.isRootAvailable(appContext)) {
            PrivilegeManager.Root.uninstallSilent(appContext, packageName);
            return;
        }
        ShellSession.Result r = PrivilegeManager.shizuku().exec(
                "pm uninstall " + ShellQuote.escapeShellArg(packageName), 30);
        if (!r.success || r.stdout == null || !r.stdout.contains("Success")) {
            throw new IOException(r.stderr != null && !r.stderr.isEmpty() ? r.stderr : r.stdout);
        }
    }

    @Override
    public void runElevatedPackageCommand(String baseCommand, String packageName,
                                         boolean guardCriticalPackage) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        if (guardCriticalPackage && PackageGuards.isCriticalPackage(packageName)) {
            throw new IOException("Blocked: refusing to modify critical system app: " + packageName);
        }
        String cmd = baseCommand + " " + ShellQuote.escapeShellArg(packageName);
        if (PrivilegeManager.Root.isRootMode(appContext) && PrivilegeManager.Root.isRootAvailable(appContext)) {
            ShellSession.ShellResult r = PrivilegeManager.Root.execute(appContext, cmd, 30);
            if (!r.isSuccess()) {
                throw new IOException(r.error() != null && !r.error().isEmpty() ? r.error() : r.output());
            }
        } else {
            ShellSession.Result r = PrivilegeManager.shizuku().exec(cmd, 30);
            if (!r.success) {
                throw new IOException(r.stderr != null && !r.stderr.isEmpty() ? r.stderr : "failed");
            }
        }
    }
}
