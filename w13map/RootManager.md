# RootManager — 2488L  (sha 4f0dd79b18f8)

来源: `mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/RootManager.java` · 成员 162 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 57-57 | private | `static volatile RootManager instance(...)` |  |
| 58-58 | private | `final Context context(...)` |  |
| 59-59 | private | `volatile Boolean rootAvailable(...)` |  |
| 60-60 | private | `final Object lock(...)` |  |
| 61-61 | private | `final Object rootProbeLock(...)` |  |
| 62-62 | private | `final PersistentRootShell queryShell(...)` |  |
| 65-65 | package | `final Pattern LS_LONG_LINE(...)` |  |
| 67-75 | package | `private RootManager(...)` |  |
| 77-86 | public | `static RootManager getInstance(...)` |  |
| 88-90 | public | `static RootManager getInstance(...)` |  |
| 92-94 | public | `WorkingModePrefsPort.WorkingMode getWorkingMode(...)` |  |
| 96-104 | public | `void setWorkingMode(...)` |  |
| 106-127 | public | `boolean autoEnableRootIfAvailable(...)` |  |
| 129-132 | public | `boolean isRootMode(...)` |  |
| 135-137 | public | `boolean isRootUsable(...)` |  |
| 139-141 | public | `boolean isShizukuMode(...)` |  |
| 143-154 | public | `String suBinary(...)` |  |
| 162-164 | public | `boolean isRootAvailable(...)` | Blocking boolean probe kept for existing callers: {@code false} on a |
| 174-187 | public | `Boolean probeRootAvailable(...)` | Blocking tri-state probe for IO-thread callers (Settings probes): |
| 193-195 | public | `Boolean peekRootAvailable(...)` | Last definitive root status, or null if no probe has completed |
| 198-200 | public | `boolean isRootAvailableCached(...)` |  |
| 202-206 | private | `void notifyDocumentRootsChanged(...)` |  |
| 208-214 | public | `void refreshRootCache(...)` |  |
| 216-219 | public | `boolean isSilentInstallEnabled(...)` |  |
| 221-228 | public | `boolean isRootFileOpsEnabled(...)` |  |
| 230-233 | public | `boolean isRootExtractorEnabled(...)` |  |
| 241-270 | private | `Boolean checkRoot(...)` | One su probe. Definitive {@code TRUE}/{@code FALSE} only when the |
| 272-274 | public | `static boolean isChmodModeValid(...)` |  |
| 276-278 | public | `static boolean isChownOwnerValid(...)` |  |
| 280-282 | public | `static boolean isRebootModeValid(...)` |  |
| 285-287 | public | `ShellResult execute(...)` |  |
| 289-294 | public | `ShellResult execute(...)` |  |
| 296-298 | private | `ShellResult spawnSu(...)` |  |
| 309-311 | private | `ShellResult spawnSu(...)` | Runs {@code command} as root, forwarding {@link ShellProgress} markers from |
| 322-417 | package | `ShellResult spawnSu(...)` | Runs a command, honouring a pause / cancel token while it runs. |
| 425-433 | private | `void runSignalCommand(...)` | Runs a signal command with root rights. |
| 435-442 | public | `static String[] suCommandForFs(...)` |  |
| 444-451 | package | `String[] suCommandForNs(...)` |  |
| 453-455 | private | `String[] suCommandForFs(...)` |  |
| 457-459 | public | `ShellResult executeGlobalNs(...)` |  |
| 461-463 | public | `ShellResult executeGlobalNs(...)` |  |
| 468-478 | public | `ShellResult executeGlobalNs(...)` | Runs a command in the global mount namespace with a pause / cancel token. |
| 480-480 | private | `volatile int nsWinner(...)` |  |
| 481-481 | private | `volatile boolean nsProbing(...)` |  |
| 483-503 | public | `void kickNsProbe(...)` |  |
| 505-510 | public | `boolean prefersGlobalNs(...)` |  |
| 512-522 | private | `boolean probeNamespaces(...)` |  |
| 524-526 | public | `ShellResult executeFs(...)` |  |
| 528-530 | public | `ShellResult executeFs(...)` |  |
| 535-550 | public | `ShellResult executeFs(...)` | Runs a command with a pause / cancel token attached. |
| 552-615 | public | `ShellResult executeWithInput(...)` |  |
| 618-626 | public | `List<String> listFiles(...)` |  |
| 628-636 | public | `List<String> listFilesDetailed(...)` |  |
| 638-643 | public | `boolean exists(...)` |  |
| 645-656 | public | `boolean isDirectory(...)` |  |
| 658-663 | public | `boolean isFile(...)` |  |
| 665-677 | public | `long getFileSize(...)` |  |
| 679-679 | package | `String emulatedAlias(...)` |  |
| 681-689 | public | `String getPermissions(...)` |  |
| 691-698 | public | `String getOwner(...)` |  |
| 700-712 | public | `File[] listRootFiles(...)` |  |
| 714-724 | public | `void chmod(...)` |  |
| 732-747 | public | `void chmodFs(...)` | chmod through the mount-namespace probe. Reading a file's mode uses |
| 749-768 | public | `void chown(...)` |  |
| 770-778 | public | `void mkdir(...)` |  |
| 780-806 | public | `void delete(...)` |  |
| 808-825 | public | `void deleteFile(...)` |  |
| 837-857 | private | `String rmProbe(...)` | Runs one {@code rm} followed by an existence probe of the same path. |
| 859-861 | public | `void rename(...)` |  |
| 872-884 | public | `void rename(...)` | Moves one path with {@code mv}, with a pause / cancel token attached. |
| 887-889 | private | `boolean isGone(...)` |  |
| 891-895 | public | `void copyFile(...)` |  |
| 902-906 | public | `void copyFilePreserving(...)` | Copies with mode, ownership and timestamps in one step. Copying and then |
| 908-912 | public | `void copyDir(...)` |  |
| 914-918 | public | `void copyDirPreserving(...)` |  |
| 929-931 | public | `void copyAllPreserving(...)` | Runs every copy in one shell process. Copying item by item cost one |
| 933-935 | public | `void copyAllPreserving(...)` |  |
| 940-977 | public | `void copyAllPreserving(...)` | Copies a batch, with a pause / cancel token attached to the shell. |
| 988-990 | public | `void moveAll(...)` | Moves a whole selection in one {@code su} round trip. |
| 995-1033 | public | `void moveAll(...)` | Moves a batch, with a pause / cancel token attached to the shell. |
| 1048-1060 | private | `boolean moveCompletedDespiteError(...)` | True when a "failed" {@code mv} batch actually landed. |
| 1075-1077 | public | `List<String> deleteAll(...)` | Removes every path in one shell process. Deleting a selection item by |
| 1079-1081 | public | `List<String> deleteAll(...)` |  |
| 1086-1137 | public | `List<String> deleteAll(...)` | Deletes a batch, with a pause / cancel token attached to the shell. |
| 1140-1169 | private | `List<String> deleteSharedPaths(...)` |  |
| 1184-1186 | public | `List<String> deleteTree(...)` | Deletes each path recursively, reporting progress as it goes. |
| 1191-1241 | public | `List<String> deleteTree(...)` | Deletes each path recursively, with a pause / cancel token attached. |
| 1247-1257 | public | `int countDirs(...)` | Number of directories under {@code paths}, which is the unit |
| 1259-1261 | package | `int parseCountMarker(...)` |  |
| 1271-1273 | public | `FileUtils.Measure measure(...)` | Counts files and totals bytes across {@code paths} using the root shell, |
| 1282-1304 | public | `FileUtils.MeasureSet measureSet(...)` | Same as {@link #measure} but also returns one entry per input path, so a |
| 1311-1353 | package | `FileUtils.MeasureSet parseMeasureSet(...)` | Reads the {@code @@MPM <bytes> <files>} total line and the |
| 1355-1363 | public | `void touch(...)` |  |
| 1365-1373 | public | `void ln(...)` |  |
| 1375-1379 | public | `String readFile(...)` |  |
| 1381-1383 | public | `void writeFile(...)` |  |
| 1385-1387 | public | `void appendFile(...)` |  |
| 1389-1430 | private | `void writeFileCore(...)` |  |
| 1432-1436 | public | `void copyToRoot(...)` |  |
| 1438-1440 | public | `void installSilent(...)` |  |
| 1448-1506 | public | `void installWithInstaller(...)` | Session-based silent install that attributes the install to |
| 1508-1508 | private | `volatile String lastInstallWarning(...)` |  |
| 1510-1512 | public | `String getLastInstallWarning(...)` |  |
| 1514-1525 | private | `void cleanupInstallTag(...)` |  |
| 1527-1529 | private | `static String parseSessionId(...)` |  |
| 1531-1533 | public | `void installSplitSilent(...)` |  |
| 1535-1546 | public | `void uninstallSilent(...)` |  |
| 1548-1557 | public | `void clearAppData(...)` |  |
| 1559-1568 | public | `void forceStopApp(...)` |  |
| 1570-1576 | public | `void enableApp(...)` |  |
| 1578-1587 | public | `void disableApp(...)` |  |
| 1589-1592 | public | `String getAppApkPath(...)` |  |
| 1594-1613 | public | `List<String> getAppApkPaths(...)` |  |
| 1615-1628 | public | `String getAppUid(...)` |  |
| 1630-1632 | private | `static String findUidInDump(...)` |  |
| 1634-1663 | public | `List<String> getAppDataDirs(...)` |  |
| 1665-1675 | public | `List<String> getInstalledPackages(...)` |  |
| 1678-1682 | public | `void remountSystem(...)` |  |
| 1684-1696 | public | `void reboot(...)` |  |
| 1698-1706 | public | `List<String> getRunningProcesses(...)` |  |
| 1708-1710 | public | `String getBuildProp(...)` |  |
| 1712-1715 | public | `boolean isSystemRemountedRW(...)` |  |
| 1717-1723 | public | `void backupAppData(...)` |  |
| 1725-1753 | public | `void restoreAppData(...)` |  |
| 1755-1759 | public | `static final long MAX_STAGE_BYTES(...)` |  |
| 1761-1774 | public | `boolean needsRootFor(...)` |  |
| 1776-1823 | public | `RootEntry statEntry(...)` |  |
| 1825-1831 | public | `File[] listRootFilesWithStat(...)` |  |
| 1833-1834 | private | `record ListCacheEntry(...)` |  |
| 1836-1836 | private | `final LruCache<String, ListCacheEntry> listCache(...)` |  |
| 1837-1837 | private | `static final long LIST_CACHE_TTL(...)` |  |
| 1838-1841 | private | `static final long PACKAGE_ROOT_CACHE_TTL(...)` |  |
| 1843-1845 | private | `static boolean isStaticSystemDir(...)` |  |
| 1847-1847 | private | `static boolean isPackageRootDir(...)` |  |
| 1849-1863 | private | `synchronized File[] cachedList(...)` |  |
| 1865-1875 | private | `synchronized void putCachedList(...)` |  |
| 1877-1889 | public | `synchronized void invalidatePath(...)` |  |
| 1891-1906 | public | `synchronized void invalidateTree(...)` |  |
| 1908-1914 | private | `static String canonicalCacheKey(...)` |  |
| 1916-1916 | private | `static String trimTrailingSlash(...)` |  |
| 1918-1918 | private | `static String parentOfPath(...)` |  |
| 1920-1925 | public | `synchronized void invalidateListCache(...)` |  |
| 1927-1956 | private | `File[] listRootFilesFresh(...)` |  |
| 1958-1973 | private | `static File[] remapParent(...)` |  |
| 1975-1982 | private | `File[] listRootFilesLsLong(...)` |  |
| 1984-1998 | private | `static long parseLsTime(...)` |  |
| 2000-2006 | private | `static long parseLsDateTime(...)` |  |
| 2015-2072 | package | `long parseLsDateTimeFlexible(...)` | Parses the date field of an {@code ls -l} line. Toybox prints several |
| 2074-2076 | private | `static boolean isAppDataDir(...)` |  |
| 2078-2092 | private | `static File[] unionRootFiles(...)` |  |
| 2094-2152 | public | `File[] listAppDataDirsExplicit(...)` |  |
| 2154-2187 | private | `void parseStatLines(...)` |  |
| 2189-2213 | public | `File[] listRootFilesPortable(...)` |  |
| 2215-2234 | public | `File[] listRootFilesDetailed(...)` |  |
| 2244-2279 | public | `ParcelFileDescriptor openReadPipe(...)` | Streams a root-only file into a pipe and hands out the read end. |
| 2281-2286 | private | `static void closeQuietly(...)` |  |
| 2288-2346 | public | `long streamFromRoot(...)` |  |
| 2354-2400 | public | `void streamToRoot(...)` | Binary-safe root write-back: streams a local staged file into |
| 2401-2404 | public | `String getMountInfo(...)` |  |
| 2406-2409 | public | `boolean isMountedRW(...)` |  |
| 2411-2436 | public | `List<String> listUsers(...)` |  |
| 2438-2486 | public | `List<String> listGroups(...)` |  |
