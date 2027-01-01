package io.github.abdurazaaqmohammed.domain.tools.appops;

import java.util.ArrayList;
import java.util.List;

/** Pure value snapshot of package metadata, battery/network state, permissions, and app ops. */
public final class AppOpsDetailInfo {
    public String packageName;
    public String label;
    public int uid;
    public String versionName;
    public int targetSdk;
    public int minSdk;
    public String primaryAbi;
    public String dataDir;
    public String installer;
    public String signaturesSha256;
    public long firstInstallTime;
    public long lastUpdateTime;
    public boolean isDebuggable;
    public boolean isBackupAllowed;
    public boolean hasLauncherEntry;
    public boolean isEnabled = true;
    public boolean isSuspended = false;
    public boolean elevatedAvailable = true;

    public String standbyBucket = "Active";
    public boolean isIgnoringBatteryOptimizations = false;
    public boolean isNetworkBlocked = false;

    public final List<AppOpsPermissionInfo> systemPermissions = new ArrayList<>();
    public final List<AppOpsPermissionInfo> runtimePermissions = new ArrayList<>();
    public final List<AppOpsEntryInfo> appOps = new ArrayList<>();
}
