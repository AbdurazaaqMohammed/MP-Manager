# RootManager — 1961L  (sha d112bb4f0836)

来源: `mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/RootManager.java` · 成员 157 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 57-57 | private | `static volatile RootManager instance(...)` |  |
| 58-58 | package | `Context context(...)` |  |
| 59-59 | package | `volatile Boolean rootAvailable(...)` |  |
| 60-60 | package | `Object lock(...)` |  |
| 61-61 | package | `Object rootProbeLock(...)` |  |
| 62-62 | package | `PersistentRootShell queryShell(...)` |  |
| 63-63 | private | `final RootModeGates modeGates(...)` |  |
| 64-64 | private | `final RootShellRunner shellRunner(...)` |  |
| 67-67 | package | `final Pattern LS_LONG_LINE(...)` |  |
| 69-77 | package | `private RootManager(...)` |  |
| 79-88 | public | `static RootManager getInstance(...)` |  |
| 90-92 | public | `static RootManager getInstance(...)` |  |
| 94-94 | public | `WorkingModePrefsPort.WorkingMode getWorkingMode(...)` |  |
| 95-95 | public | `void setWorkingMode(...)` |  |
| 96-96 | public | `boolean autoEnableRootIfAvailable(...)` |  |
| 97-97 | public | `boolean isRootMode(...)` |  |
| 98-98 | public | `boolean isRootUsable(...)` |  |
| 99-99 | public | `boolean isShizukuMode(...)` |  |
| 100-100 | public | `String suBinary(...)` |  |
| 101-101 | public | `boolean isRootAvailable(...)` |  |
| 102-102 | public | `Boolean probeRootAvailable(...)` |  |
| 103-103 | public | `Boolean peekRootAvailable(...)` |  |
| 104-104 | public | `boolean isRootAvailableCached(...)` |  |
| 105-105 | public | `void refreshRootCache(...)` |  |
| 106-106 | public | `boolean isSilentInstallEnabled(...)` |  |
| 107-107 | public | `boolean isRootFileOpsEnabled(...)` |  |
| 108-108 | public | `boolean isRootExtractorEnabled(...)` |  |
| 109-109 | public | `ShellResult execute(...)` |  |
| 110-110 | public | `ShellResult execute(...)` |  |
| 111-111 | public | `ShellResult executeGlobalNs(...)` |  |
| 112-112 | public | `ShellResult executeGlobalNs(...)` |  |
| 113-114 | public | `ShellResult executeGlobalNs(...)` |  |
| 115-115 | public | `void kickNsProbe(...)` |  |
| 116-116 | public | `boolean prefersGlobalNs(...)` |  |
| 117-117 | public | `ShellResult executeFs(...)` |  |
| 118-118 | public | `ShellResult executeFs(...)` |  |
| 119-120 | public | `ShellResult executeFs(...)` |  |
| 121-121 | public | `ShellResult executeWithInput(...)` |  |
| 122-122 | public | `static String[] suCommandForFs(...)` |  |
| 123-123 | package | `String[] suCommandForNs(...)` |  |
| 125-127 | public | `static boolean isChmodModeValid(...)` |  |
| 129-131 | public | `static boolean isChownOwnerValid(...)` |  |
| 133-135 | public | `static boolean isRebootModeValid(...)` |  |
| 139-141 | private | `String[] suCommandForFs(...)` |  |
| 143-143 | package | `volatile int nsWinner(...)` |  |
| 144-144 | package | `volatile boolean nsProbing(...)` |  |
| 146-154 | public | `List<String> listFiles(...)` |  |
| 156-164 | public | `List<String> listFilesDetailed(...)` |  |
| 166-171 | public | `boolean exists(...)` |  |
| 173-184 | public | `boolean isDirectory(...)` |  |
| 186-191 | public | `boolean isFile(...)` |  |
| 193-205 | public | `long getFileSize(...)` |  |
| 207-207 | package | `String emulatedAlias(...)` |  |
| 209-217 | public | `String getPermissions(...)` |  |
| 219-226 | public | `String getOwner(...)` |  |
| 228-240 | public | `File[] listRootFiles(...)` |  |
| 242-252 | public | `void chmod(...)` |  |
| 260-275 | public | `void chmodFs(...)` | chmod through the mount-namespace probe. Reading a file's mode uses |
| 277-296 | public | `void chown(...)` |  |
| 298-306 | public | `void mkdir(...)` |  |
| 308-334 | public | `void delete(...)` |  |
| 336-353 | public | `void deleteFile(...)` |  |
| 365-385 | private | `String rmProbe(...)` | Runs one {@code rm} followed by an existence probe of the same path. |
| 387-389 | public | `void rename(...)` |  |
| 400-412 | public | `void rename(...)` | Moves one path with {@code mv}, with a pause / cancel token attached. |
| 415-417 | private | `boolean isGone(...)` |  |
| 419-423 | public | `void copyFile(...)` |  |
| 430-434 | public | `void copyFilePreserving(...)` | Copies with mode, ownership and timestamps in one step. Copying and then |
| 436-440 | public | `void copyDir(...)` |  |
| 442-446 | public | `void copyDirPreserving(...)` |  |
| 457-459 | public | `void copyAllPreserving(...)` | Runs every copy in one shell process. Copying item by item cost one |
| 461-463 | public | `void copyAllPreserving(...)` |  |
| 468-505 | public | `void copyAllPreserving(...)` | Copies a batch, with a pause / cancel token attached to the shell. |
| 516-518 | public | `void moveAll(...)` | Moves a whole selection in one {@code su} round trip. |
| 523-561 | public | `void moveAll(...)` | Moves a batch, with a pause / cancel token attached to the shell. |
| 576-588 | private | `boolean moveCompletedDespiteError(...)` | True when a "failed" {@code mv} batch actually landed. |
| 603-605 | public | `List<String> deleteAll(...)` | Removes every path in one shell process. Deleting a selection item by |
| 607-609 | public | `List<String> deleteAll(...)` |  |
| 614-665 | public | `List<String> deleteAll(...)` | Deletes a batch, with a pause / cancel token attached to the shell. |
| 668-697 | private | `List<String> deleteSharedPaths(...)` |  |
| 712-714 | public | `List<String> deleteTree(...)` | Deletes each path recursively, reporting progress as it goes. |
| 719-769 | public | `List<String> deleteTree(...)` | Deletes each path recursively, with a pause / cancel token attached. |
| 775-785 | public | `int countDirs(...)` | Number of directories under {@code paths}, which is the unit |
| 787-789 | package | `int parseCountMarker(...)` |  |
| 799-801 | public | `FileUtils.Measure measure(...)` | Counts files and totals bytes across {@code paths} using the root shell, |
| 810-832 | public | `FileUtils.MeasureSet measureSet(...)` | Same as {@link #measure} but also returns one entry per input path, so a |
| 839-881 | package | `FileUtils.MeasureSet parseMeasureSet(...)` | Reads the {@code @@MPM <bytes> <files>} total line and the |
| 883-891 | public | `void touch(...)` |  |
| 893-901 | public | `void ln(...)` |  |
| 903-907 | public | `String readFile(...)` |  |
| 909-911 | public | `void writeFile(...)` |  |
| 913-915 | public | `void appendFile(...)` |  |
| 917-958 | private | `void writeFileCore(...)` |  |
| 960-964 | public | `void copyToRoot(...)` |  |
| 966-968 | public | `void installSilent(...)` |  |
| 976-1034 | public | `void installWithInstaller(...)` | Session-based silent install that attributes the install to |
| 1036-1036 | private | `volatile String lastInstallWarning(...)` |  |
| 1038-1040 | public | `String getLastInstallWarning(...)` |  |
| 1042-1053 | private | `void cleanupInstallTag(...)` |  |
| 1055-1057 | private | `static String parseSessionId(...)` |  |
| 1059-1061 | public | `void installSplitSilent(...)` |  |
| 1063-1074 | public | `void uninstallSilent(...)` |  |
| 1076-1085 | public | `void clearAppData(...)` |  |
| 1087-1096 | public | `void forceStopApp(...)` |  |
| 1098-1104 | public | `void enableApp(...)` |  |
| 1106-1115 | public | `void disableApp(...)` |  |
| 1117-1120 | public | `String getAppApkPath(...)` |  |
| 1122-1141 | public | `List<String> getAppApkPaths(...)` |  |
| 1143-1156 | public | `String getAppUid(...)` |  |
| 1158-1160 | private | `static String findUidInDump(...)` |  |
| 1162-1191 | public | `List<String> getAppDataDirs(...)` |  |
| 1193-1203 | public | `List<String> getInstalledPackages(...)` |  |
| 1206-1210 | public | `void remountSystem(...)` |  |
| 1212-1224 | public | `void reboot(...)` |  |
| 1226-1234 | public | `List<String> getRunningProcesses(...)` |  |
| 1236-1238 | public | `String getBuildProp(...)` |  |
| 1240-1243 | public | `boolean isSystemRemountedRW(...)` |  |
| 1245-1251 | public | `void backupAppData(...)` |  |
| 1253-1281 | public | `void restoreAppData(...)` |  |
| 1283-1287 | public | `static final long MAX_STAGE_BYTES(...)` |  |
| 1289-1302 | public | `boolean needsRootFor(...)` |  |
| 1304-1351 | public | `RootEntry statEntry(...)` |  |
| 1353-1359 | public | `File[] listRootFilesWithStat(...)` |  |
| 1361-1362 | private | `record ListCacheEntry(...)` |  |
| 1364-1364 | private | `final LruCache<String, ListCacheEntry> listCache(...)` |  |
| 1365-1365 | private | `static final long LIST_CACHE_TTL(...)` |  |
| 1366-1369 | private | `static final long PACKAGE_ROOT_CACHE_TTL(...)` |  |
| 1371-1373 | private | `static boolean isStaticSystemDir(...)` |  |
| 1375-1375 | private | `static boolean isPackageRootDir(...)` |  |
| 1377-1391 | private | `synchronized File[] cachedList(...)` |  |
| 1393-1403 | private | `synchronized void putCachedList(...)` |  |
| 1405-1417 | public | `synchronized void invalidatePath(...)` |  |
| 1419-1434 | public | `synchronized void invalidateTree(...)` |  |
| 1436-1442 | private | `static String canonicalCacheKey(...)` |  |
| 1444-1444 | private | `static String trimTrailingSlash(...)` |  |
| 1446-1446 | private | `static String parentOfPath(...)` |  |
| 1448-1453 | public | `synchronized void invalidateListCache(...)` |  |
| 1455-1484 | private | `File[] listRootFilesFresh(...)` |  |
| 1486-1501 | private | `static File[] remapParent(...)` |  |
| 1503-1510 | private | `File[] listRootFilesLsLong(...)` |  |
| 1512-1526 | private | `static long parseLsTime(...)` |  |
| 1528-1534 | private | `static long parseLsDateTime(...)` |  |
| 1543-1545 | package | `long parseLsDateTimeFlexible(...)` | Parses the date field of an {@code ls -l} line. Toybox prints several |
| 1547-1549 | private | `static boolean isAppDataDir(...)` |  |
| 1551-1565 | private | `static File[] unionRootFiles(...)` |  |
| 1567-1625 | public | `File[] listAppDataDirsExplicit(...)` |  |
| 1627-1660 | private | `void parseStatLines(...)` |  |
| 1662-1686 | public | `File[] listRootFilesPortable(...)` |  |
| 1688-1707 | public | `File[] listRootFilesDetailed(...)` |  |
| 1717-1752 | public | `ParcelFileDescriptor openReadPipe(...)` | Streams a root-only file into a pipe and hands out the read end. |
| 1754-1759 | private | `static void closeQuietly(...)` |  |
| 1761-1819 | public | `long streamFromRoot(...)` |  |
| 1827-1873 | public | `void streamToRoot(...)` | Binary-safe root write-back: streams a local staged file into |
| 1874-1877 | public | `String getMountInfo(...)` |  |
| 1879-1882 | public | `boolean isMountedRW(...)` |  |
| 1884-1909 | public | `List<String> listUsers(...)` |  |
| 1911-1959 | public | `List<String> listGroups(...)` |  |
