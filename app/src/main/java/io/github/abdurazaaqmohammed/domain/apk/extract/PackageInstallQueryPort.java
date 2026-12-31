package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Port for install-package discovery, package metadata queries, app details
 * preferences, system package intents, and privileged package/data operations.
 * All methods take plain values and return pure data or success booleans; UI
 * maps failures to localized feedback.
 */
public interface PackageInstallQueryPort {

    // ---- Install package discovery ----

    List<InstallPackageInfo> scanInstallPackages();

    InstallPackageInfo.Format detectPackageFormat(String fileName);

    /** Picks the split carrying the main install manifest (base name first, else largest). */
    File findBaseSplitApk(List<File> apkFiles);

    /** Maps each split file to a unique .apk session entry name. */
    Map<String, File> nameSplits(List<File> apkFiles);

    /** Lists .apk files sitting beside {@code baseApk} (or in its folder if base path is null). */
    List<File> listSiblingApks(File baseApk);

    // ---- Package and archive metadata ----

    String getPackageNameForArchive(File apkFile);

    /** Loads the archive's application label, or null when unavailable. */
    String getArchiveLabel(File apkFile);

    /** Loads the archive's application label, falling back to file name. */
    String getArchiveDisplayName(File apkFile);

    List<String> getPackageActivities(String packageName);

    String getAndroidVersionName(int sdk);

    String getInstallerDisplayName(String installerPackage);

    boolean isPackageInstalled(String packageName);

    String formatDate(long millis, String pattern);

    // ---- Installed packages and detail snapshots ----

    /** Loads all installed packages sorted by {@code sortMode} (0 name, 1 updated desc, else installed desc). */
    List<PackageDetails> loadInstalledPackages(int sortMode);

    List<PackageDetails> loadInstalledPackages(int sortMode, Set<String> hiddenDetailIds);

    /**
     * Variant reusing an already-fetched list of installed-package snapshots to
     * avoid a second fetch on initial Extract load.
     */
    default List<PackageDetails> loadInstalledPackages(
            int sortMode, Set<String> hiddenDetailIds, List<InstallPackageInfo> preloaded) {
        return loadInstalledPackages(sortMode, hiddenDetailIds);
    }

    /**
     * Returns pure installed-package snapshots for the current user, or null when
     * the platform data is unavailable. Implementations map platform package data
     * at the data edge.
     */
    List<InstallPackageInfo> snapshotInstalledPackages();

    /** Fills optional installer/data-dir/size fields omitted from an earlier snapshot. */
    void fillMissingPackageDetails(PackageDetails details, Set<String> hiddenDetailIds);

    /** Loads the persisted cached package list for instant painting, or null when absent. */
    CachedPackageSnapshot loadCachedPackages(boolean system, String dateFormat);

    void saveCachedPackages(boolean system, int sortMode, List<PackageDetails> apps);

    // ---- App details screen configuration ----

    List<AppDetailItemInfo> getDetailItems();

    /** Action dispatch code for a detail config item id, or -1 when not an action. */
    int detailActionCode(String id);

    List<String> getDetailOrder();

    void setDetailOrder(List<String> order);

    Set<String> getHiddenDetailKeys();

    void setHiddenDetailKeys(Set<String> hidden);

    boolean isDetailHidden(String id);

    void toggleDetailHidden(String id);

    Set<String> defaultHiddenDetailKeys();

    // ---- System intents launched from app context (returns false when unavailable) ----

    boolean installViaSystem(File apkFile);

    boolean launchApp(String packageName);

    boolean launchActivity(String packageName, String activityName);

    boolean openPlayStore(String packageName);

    boolean openAppInfoSettings(String packageName);

    boolean requestUninstall(String packageName);

    // ---- Privileged capabilities, data backup, and package actions ----

    boolean canSaveAppData();

    boolean isRootActionAvailable();

    boolean isRootExtractorAvailable();

    boolean hasElevatedShell();

    String backupAppData(String packageName) throws IOException;

    String readAppDataOwner(String packageName);

    void restoreAppData(String packageName, String archive, String owner) throws IOException;

    void deleteAppDataBackup(String archive);

    /** Attempts a silent privileged uninstall without UI; false means caller should fall back. */
    boolean uninstallAppSilently(String packageName);

    void clearAppData(String packageName) throws IOException;

    void forceStopApp(String packageName) throws IOException;

    void setAppEnabled(String packageName, boolean enabled) throws IOException;

    void uninstallRoot(String packageName) throws IOException;

    /** Root-or-shizuku elevated uninstall with critical package guards. */
    void uninstallElevated(String packageName) throws IOException;

    /** Runs an elevated pm/am shell command such as "pm clear" with package guards. */
    void runElevatedPackageCommand(String baseCommand, String packageName, boolean guardCriticalPackage)
            throws IOException;
}
