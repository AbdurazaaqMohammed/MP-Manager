package io.github.abdurazaaqmohammed.domain.tools.appops;

import java.util.List;

/**
 * Port for package listing, app operation and permission reads/writes, and package actions.
 * Callers run slow or mutating methods off the main thread.
 */
public interface AppOpsPort {

    List<AppOpsItemInfo> loadInstalledApps();

    /** Cached app list when fresh, or null on a cache miss. */
    List<AppOpsItemInfo> getCachedInstalledApps();

    void invalidateAppListCache();

    void clearCache();

    AppOpsDetailInfo loadAppDetails(String packageName);

    boolean hasElevatedBackend();

    List<String> channelStatusLines();

    String lastError();

    String formatRelativeTimeToDate(String raw);

    boolean isPackageNameValid(String packageName);

    boolean isCriticalPackage(String packageName);

    AppOpsCommandResult execElevated(String command);

    AppOpsCommandResult execElevated(String command, int timeoutSeconds);

    boolean setAppOpMode(String packageName, String opName, String mode);

    boolean setAppOpMode(String packageName, String opName, String mode, boolean applyUidMode);

    boolean setPermissionGranted(String packageName, String permName, boolean grant);

    boolean setStandbyBucket(String packageName, String bucket);

    boolean setIgnoreBatteryOptimization(String packageName, boolean ignore);

    boolean setNetworkBlocked(int uid, boolean block);

    boolean forceStopApp(String packageName);

    boolean suspendApp(String packageName, boolean suspend);

    boolean enableDisableApp(String packageName, boolean enable);

    boolean clearAppData(String packageName);

    boolean uninstallApp(String packageName);
}
