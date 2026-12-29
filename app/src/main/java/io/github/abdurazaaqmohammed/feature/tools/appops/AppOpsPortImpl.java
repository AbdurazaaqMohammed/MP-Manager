package io.github.abdurazaaqmohammed.feature.tools.appops;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsCommandResult;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsDetailInfo;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsEntryInfo;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsItemInfo;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPermissionInfo;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPort;
import io.github.abdurazaaqmohammed.feature.system.appops.AppItem;
import io.github.abdurazaaqmohammed.feature.system.appops.AppOpsCache;
import io.github.abdurazaaqmohammed.feature.system.appops.AppOpsDetailData;
import io.github.abdurazaaqmohammed.feature.system.appops.AppOpsEngine;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;

/** Adapter delegating {@link AppOpsPort} to the existing AppOps engine, cache, and package guards. */
public final class AppOpsPortImpl implements AppOpsPort {
    private final Context appContext;

    public AppOpsPortImpl(Context context) {
        if (context == null) throw new IllegalArgumentException("context is required");
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
    }

    @Override
    public List<AppOpsItemInfo> loadInstalledApps() {
        return toItemInfos(AppOpsEngine.loadInstalledApps(appContext));
    }

    @Override
    public List<AppOpsItemInfo> getCachedInstalledApps() {
        List<AppItem> cached = AppOpsCache.getCachedAppList();
        return cached == null ? null : toItemInfos(cached);
    }

    @Override
    public void invalidateAppListCache() {
        AppOpsCache.invalidateAppList();
    }

    @Override
    public void clearCache() {
        AppOpsCache.clear();
    }

    @Override
    public AppOpsDetailInfo loadAppDetails(String packageName) {
        return toDetailInfo(AppOpsEngine.loadAppDetails(appContext, packageName));
    }

    @Override
    public boolean hasElevatedBackend() {
        return AppOpsEngine.hasElevatedBackend(appContext);
    }

    @Override
    public List<String> channelStatusLines() {
        return new ArrayList<>(AppOpsEngine.channelStatusLines(appContext));
    }

    @Override
    public String lastError() {
        return AppOpsEngine.lastError();
    }

    @Override
    public String formatRelativeTimeToDate(String raw) {
        return AppOpsEngine.formatRelativeTimeToDate(raw);
    }

    @Override
    public boolean isPackageNameValid(String packageName) {
        return PackageGuards.isPackageNameValid(packageName);
    }

    @Override
    public boolean isCriticalPackage(String packageName) {
        return PackageGuards.isCriticalPackage(packageName);
    }

    @Override
    public AppOpsCommandResult execElevated(String command) {
        return toCommandResult(AppOpsEngine.execElevated(appContext, command));
    }

    @Override
    public AppOpsCommandResult execElevated(String command, int timeoutSeconds) {
        return toCommandResult(AppOpsEngine.execElevated(appContext, command, timeoutSeconds));
    }

    @Override
    public boolean setAppOpMode(String packageName, String opName, String mode) {
        return AppOpsEngine.setAppOpMode(appContext, packageName, opName, mode);
    }

    @Override
    public boolean setAppOpMode(String packageName, String opName, String mode, boolean applyUidMode) {
        return AppOpsEngine.setAppOpMode(appContext, packageName, opName, mode, applyUidMode);
    }

    @Override
    public boolean setPermissionGranted(String packageName, String permName, boolean grant) {
        return AppOpsEngine.setPermissionGranted(appContext, packageName, permName, grant);
    }

    @Override
    public boolean setStandbyBucket(String packageName, String bucket) {
        return AppOpsEngine.setStandbyBucket(appContext, packageName, bucket);
    }

    @Override
    public boolean setIgnoreBatteryOptimization(String packageName, boolean ignore) {
        return AppOpsEngine.setIgnoreBatteryOptimization(appContext, packageName, ignore);
    }

    @Override
    public boolean setNetworkBlocked(int uid, boolean block) {
        return AppOpsEngine.setNetworkBlocked(appContext, uid, block);
    }

    @Override
    public boolean forceStopApp(String packageName) {
        return AppOpsEngine.forceStopApp(appContext, packageName);
    }

    @Override
    public boolean suspendApp(String packageName, boolean suspend) {
        return AppOpsEngine.suspendApp(appContext, packageName, suspend);
    }

    @Override
    public boolean enableDisableApp(String packageName, boolean enable) {
        return AppOpsEngine.enableDisableApp(appContext, packageName, enable);
    }

    @Override
    public boolean clearAppData(String packageName) {
        return AppOpsEngine.clearAppData(appContext, packageName);
    }

    @Override
    public boolean uninstallApp(String packageName) {
        return AppOpsEngine.uninstallApp(appContext, packageName);
    }

    private static List<AppOpsItemInfo> toItemInfos(List<AppItem> source) {
        List<AppOpsItemInfo> out = new ArrayList<>();
        if (source != null) {
            for (AppItem item : source) {
                if (item == null) continue;
                out.add(new AppOpsItemInfo(item.packageName, item.label, item.isSystem,
                        item.isEnabled, item.isHidden, item.lastUpdateTime));
            }
        }
        return out;
    }

    private static AppOpsPermissionInfo toPermissionInfo(AppOpsDetailData.PermissionEntry p) {
        return new AppOpsPermissionInfo(p.name, p.label, p.description, p.isGranted,
                p.isFakeGranted, p.opName, p.opMode, p.uidMode);
    }

    private static AppOpsEntryInfo toEntryInfo(AppOpsDetailData.AppOpEntry op) {
        return new AppOpsEntryInfo(op.opName, op.label, op.description, op.mode,
                op.lastAccessTime, op.rejectTime);
    }

    private static AppOpsDetailInfo toDetailInfo(AppOpsDetailData src) {
        if (src == null) return null;
        AppOpsDetailInfo out = new AppOpsDetailInfo();
        out.packageName = src.packageName;
        out.label = src.label;
        out.uid = src.uid;
        out.versionName = src.versionName;
        out.targetSdk = src.targetSdk;
        out.minSdk = src.minSdk;
        out.primaryAbi = src.primaryAbi;
        out.dataDir = src.dataDir;
        out.installer = src.installer;
        out.signaturesSha256 = src.signaturesSha256;
        out.firstInstallTime = src.firstInstallTime;
        out.lastUpdateTime = src.lastUpdateTime;
        out.isDebuggable = src.isDebuggable;
        out.isBackupAllowed = src.isBackupAllowed;
        out.hasLauncherEntry = src.hasLauncherEntry;
        out.isEnabled = src.isEnabled;
        out.isSuspended = src.isSuspended;
        out.elevatedAvailable = src.elevatedAvailable;
        out.standbyBucket = src.standbyBucket;
        out.isIgnoringBatteryOptimizations = src.isIgnoringBatteryOptimizations;
        out.isNetworkBlocked = src.isNetworkBlocked;
        for (AppOpsDetailData.PermissionEntry p : src.systemPermissions) {
            if (p != null) out.systemPermissions.add(toPermissionInfo(p));
        }
        for (AppOpsDetailData.PermissionEntry p : src.runtimePermissions) {
            if (p != null) out.runtimePermissions.add(toPermissionInfo(p));
        }
        for (AppOpsDetailData.AppOpEntry op : src.appOps) {
            if (op != null) out.appOps.add(toEntryInfo(op));
        }
        return out;
    }

    private static AppOpsCommandResult toCommandResult(ShellSession.ShellResult r) {
        if (r == null) return new AppOpsCommandResult(-1, "", "No result", false);
        return new AppOpsCommandResult(r.exitCode(), r.output(), r.error(), r.isSuccess());
    }
}
