# RootManager — 2577L  (sha 0dbfb1da4af4)

来源: `mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/RootManager.java` · 成员 164 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 57-57 | private | `static volatile RootManager instance(...)` |  |
| 58-58 | package | `Context context(...)` |  |
| 59-59 | package | `volatile Boolean rootAvailable(...)` |  |
| 60-60 | package | `Object lock(...)` |  |
| 61-61 | package | `Object rootProbeLock(...)` |  |
| 62-62 | package | `PersistentRootShell queryShell(...)` |  |
| 65-65 | package | `final Pattern LS_LONG_LINE(...)` |  |
| 67-75 | package | `private RootManager(...)` |  |
| 77-86 | public | `static RootManager getInstance(...)` |  |
| 88-90 | public | `static RootManager getInstance(...)` |  |
| 92-94 | public | `WorkingModePrefsPort.WorkingMode getWorkingMode(...)` |  |
| 96-104 | public | `void setWorkingMode(...)` |  |
| 106-127 | public | `boolean autoEnableRootIfAvailable(...)` |  |
| 129-133 | public | `boolean isRootMode(...)` |  |
| 136-138 | public | `boolean isRootUsable(...)` |  |
| 140-142 | public | `boolean isShizukuMode(...)` |  |
| 144-155 | public | `String suBinary(...)` |  |
| 163-165 | public | `boolean isRootAvailable(...)` | Blocking boolean probe kept for existing callers: {@code false} on a |
| 175-188 | public | `Boolean probeRootAvailable(...)` | Blocking tri-state probe for IO-thread callers (Settings probes): |
| 194-196 | public | `Boolean peekRootAvailable(...)` | Last definitive root status, or null if no probe has completed |
| 199-201 | public | `boolean isRootAvailableCached(...)` |  |
| 203-207 | private | `void notifyDocumentRootsChanged(...)` |  |
| 209-215 | public | `void refreshRootCache(...)` |  |
| 217-220 | public | `boolean isSilentInstallEnabled(...)` |  |
| 222-229 | public | `boolean isRootFileOpsEnabled(...)` |  |
| 231-234 | public | `boolean isRootExtractorEnabled(...)` |  |
| 242-271 | private | `Boolean checkRoot(...)` | One su probe. Definitive {@code TRUE}/{@code FALSE} only when the |
| 273-275 | public | `static boolean isChmodModeValid(...)` |  |
| 277-279 | public | `static boolean isChownOwnerValid(...)` |  |
| 281-283 | public | `static boolean isRebootModeValid(...)` |  |
| 285-287 | public | `ShellResult execute(...)` |  |
| 289-294 | public | `ShellResult execute(...)` |  |
| 296-298 | private | `ShellResult spawnSu(...)` |  |
| 309-311 | private | `ShellResult spawnSu(...)` | Runs {@code command} as root, forwarding {@link ShellProgress} markers from |
| 322-417 | package | `ShellResult spawnSu(...)` | Runs a command, honouring a pause / cancel token while it runs. |
| 425-433 | private | `void runSignalCommand(...)` | Runs a signal command with root rights. |
| 435-442 | public | `static String[] suCommandForFs(...)` |  |
| 444-451 | package | `String[] suCommandForNs(...)` |  |
| 453-455 | package | `String[] suCommandForFs(...)` |  |
| 457-459 | public | `ShellResult executeGlobalNs(...)` |  |
| 461-463 | public | `ShellResult executeGlobalNs(...)` |  |
| 468-478 | public | `ShellResult executeGlobalNs(...)` | Runs a command in the global mount namespace with a pause / cancel token. |
| 480-480 | package | `volatile int nsWinner(...)` |  |
| 481-481 | package | `volatile boolean nsProbing(...)` |  |
| 483-503 | public | `void kickNsProbe(...)` |  |
| 505-510 | public | `boolean prefersGlobalNs(...)` |  |
| 512-522 | private | `boolean probeNamespaces(...)` |  |
| 524-530 | private | `static int parseCount(...)` |  |
| 532-534 | public | `ShellResult executeFs(...)` |  |
| 536-538 | public | `ShellResult executeFs(...)` |  |
| 543-558 | public | `ShellResult executeFs(...)` | Runs a command with a pause / cancel token attached. |
| 560-623 | public | `ShellResult executeWithInput(...)` |  |
| 626-634 | public | `List<String> listFiles(...)` |  |
| 636-644 | public | `List<String> listFilesDetailed(...)` |  |
| 646-651 | public | `boolean exists(...)` |  |
| 653-664 | public | `boolean isDirectory(...)` |  |
| 666-671 | public | `boolean isFile(...)` |  |
| 673-685 | public | `long getFileSize(...)` |  |
| 687-687 | package | `String emulatedAlias(...)` |  |
| 689-697 | public | `String getPermissions(...)` |  |
| 699-706 | public | `String getOwner(...)` |  |
| 708-720 | public | `File[] listRootFiles(...)` |  |
| 722-732 | public | `void chmod(...)` |  |
| 740-755 | public | `void chmodFs(...)` | chmod through the mount-namespace probe. Reading a file's mode uses |
| 757-776 | public | `void chown(...)` |  |
| 778-786 | public | `void mkdir(...)` |  |
| 788-814 | public | `void delete(...)` |  |
| 816-833 | public | `void deleteFile(...)` |  |
| 845-865 | private | `String rmProbe(...)` | Runs one {@code rm} followed by an existence probe of the same path. |
| 867-869 | public | `void rename(...)` |  |
| 880-892 | public | `void rename(...)` | Moves one path with {@code mv}, with a pause / cancel token attached. |
| 895-897 | private | `boolean isGone(...)` |  |
| 899-903 | public | `void copyFile(...)` |  |
| 910-914 | public | `void copyFilePreserving(...)` | Copies with mode, ownership and timestamps in one step. Copying and then |
| 916-920 | public | `void copyDir(...)` |  |
| 922-926 | public | `void copyDirPreserving(...)` |  |
| 937-939 | public | `void copyAllPreserving(...)` | Runs every copy in one shell process. Copying item by item cost one |
| 941-943 | public | `void copyAllPreserving(...)` |  |
| 948-985 | public | `void copyAllPreserving(...)` | Copies a batch, with a pause / cancel token attached to the shell. |
| 996-998 | public | `void moveAll(...)` | Moves a whole selection in one {@code su} round trip. |
| 1003-1041 | public | `void moveAll(...)` | Moves a batch, with a pause / cancel token attached to the shell. |
| 1056-1068 | private | `boolean moveCompletedDespiteError(...)` | True when a "failed" {@code mv} batch actually landed. |
| 1083-1085 | public | `List<String> deleteAll(...)` | Removes every path in one shell process. Deleting a selection item by |
| 1087-1089 | public | `List<String> deleteAll(...)` |  |
| 1094-1145 | public | `List<String> deleteAll(...)` | Deletes a batch, with a pause / cancel token attached to the shell. |
| 1148-1177 | private | `List<String> deleteSharedPaths(...)` |  |
| 1192-1194 | public | `List<String> deleteTree(...)` | Deletes each path recursively, reporting progress as it goes. |
| 1199-1249 | public | `List<String> deleteTree(...)` | Deletes each path recursively, with a pause / cancel token attached. |
| 1255-1265 | public | `int countDirs(...)` | Number of directories under {@code paths}, which is the unit |
| 1268-1280 | package | `int parseCountMarker(...)` |  |
| 1290-1292 | public | `FileUtils.Measure measure(...)` | Counts files and totals bytes across {@code paths} using the root shell, |
| 1301-1323 | public | `FileUtils.MeasureSet measureSet(...)` | Same as {@link #measure} but also returns one entry per input path, so a |
| 1330-1372 | package | `FileUtils.MeasureSet parseMeasureSet(...)` | Reads the {@code @@MPM <bytes> <files>} total line and the |
| 1374-1382 | public | `void touch(...)` |  |
| 1384-1392 | public | `void ln(...)` |  |
| 1394-1398 | public | `String readFile(...)` |  |
| 1400-1440 | public | `void writeFile(...)` |  |
| 1442-1482 | public | `void appendFile(...)` |  |
| 1484-1488 | public | `void copyToRoot(...)` |  |
| 1490-1492 | public | `void installSilent(...)` |  |
| 1500-1560 | public | `void installWithInstaller(...)` | Session-based silent install that attributes the install to |
| 1562-1562 | private | `volatile String lastInstallWarning(...)` |  |
| 1564-1566 | public | `String getLastInstallWarning(...)` |  |
| 1568-1579 | private | `void cleanupInstallTag(...)` |  |
| 1581-1583 | private | `static String parseSessionId(...)` |  |
| 1585-1587 | public | `void installSplitSilent(...)` |  |
| 1589-1600 | public | `void uninstallSilent(...)` |  |
| 1602-1611 | public | `void clearAppData(...)` |  |
| 1613-1622 | public | `void forceStopApp(...)` |  |
| 1624-1630 | public | `void enableApp(...)` |  |
| 1632-1641 | public | `void disableApp(...)` |  |
| 1643-1646 | public | `String getAppApkPath(...)` |  |
| 1648-1667 | public | `List<String> getAppApkPaths(...)` |  |
| 1669-1682 | public | `String getAppUid(...)` |  |
| 1684-1686 | private | `static String findUidInDump(...)` |  |
| 1688-1717 | public | `List<String> getAppDataDirs(...)` |  |
| 1719-1729 | public | `List<String> getInstalledPackages(...)` |  |
| 1732-1736 | public | `void remountSystem(...)` |  |
| 1738-1750 | public | `void reboot(...)` |  |
| 1752-1760 | public | `List<String> getRunningProcesses(...)` |  |
| 1762-1764 | public | `String getBuildProp(...)` |  |
| 1766-1769 | public | `boolean isSystemRemountedRW(...)` |  |
| 1771-1777 | public | `void backupAppData(...)` |  |
| 1779-1807 | public | `void restoreAppData(...)` |  |
| 1809-1813 | public | `static final long MAX_STAGE_BYTES(...)` |  |
| 1815-1828 | public | `boolean needsRootFor(...)` |  |
| 1830-1877 | public | `RootEntry statEntry(...)` |  |
| 1879-1885 | public | `File[] listRootFilesWithStat(...)` |  |
| 1887-1888 | private | `record ListCacheEntry(...)` |  |
| 1890-1890 | private | `final LruCache<String, ListCacheEntry> listCache(...)` |  |
| 1891-1891 | private | `static final long LIST_CACHE_TTL(...)` |  |
| 1892-1895 | private | `static final long PACKAGE_ROOT_CACHE_TTL(...)` |  |
| 1897-1899 | private | `static boolean isStaticSystemDir(...)` |  |
| 1901-1901 | private | `static boolean isPackageRootDir(...)` |  |
| 1903-1917 | private | `synchronized File[] cachedList(...)` |  |
| 1919-1929 | private | `synchronized void putCachedList(...)` |  |
| 1931-1943 | public | `synchronized void invalidatePath(...)` |  |
| 1945-1960 | public | `synchronized void invalidateTree(...)` |  |
| 1962-1968 | private | `static String canonicalCacheKey(...)` |  |
| 1970-1970 | private | `static String trimTrailingSlash(...)` |  |
| 1972-1972 | private | `static String parentOfPath(...)` |  |
| 1974-1979 | public | `synchronized void invalidateListCache(...)` |  |
| 1981-2010 | package | `File[] listRootFilesFresh(...)` |  |
| 2012-2027 | private | `static File[] remapParent(...)` |  |
| 2029-2036 | private | `File[] listRootFilesLsLong(...)` |  |
| 2038-2052 | private | `static long parseLsTime(...)` |  |
| 2054-2060 | private | `static long parseLsDateTime(...)` |  |
| 2069-2126 | package | `long parseLsDateTimeFlexible(...)` | Parses the date field of an {@code ls -l} line. Toybox prints several |
| 2128-2130 | private | `static boolean isAppDataDir(...)` |  |
| 2132-2146 | private | `static File[] unionRootFiles(...)` |  |
| 2148-2206 | public | `File[] listAppDataDirsExplicit(...)` |  |
| 2208-2241 | private | `void parseStatLines(...)` |  |
| 2243-2267 | public | `File[] listRootFilesPortable(...)` |  |
| 2269-2288 | public | `File[] listRootFilesDetailed(...)` |  |
| 2298-2333 | public | `ParcelFileDescriptor openReadPipe(...)` | Streams a root-only file into a pipe and hands out the read end. |
| 2335-2340 | private | `static void closeQuietly(...)` |  |
| 2342-2400 | public | `long streamFromRoot(...)` |  |
| 2408-2454 | public | `void streamToRoot(...)` | Binary-safe root write-back: streams a local staged file into |
| 2455-2458 | public | `String getMountInfo(...)` |  |
| 2460-2463 | public | `boolean isMountedRW(...)` |  |
| 2465-2490 | public | `List<String> listUsers(...)` |  |
| 2492-2508 | private | `void parsePasswd(...)` |  |
| 2510-2558 | public | `List<String> listGroups(...)` |  |
| 2560-2576 | private | `void parseGroup(...)` |  |
