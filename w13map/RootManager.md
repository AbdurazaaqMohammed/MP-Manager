# RootManager — 472L  (sha f3a501c3ec08)

来源: `mp-core/src/main/java/io/github/abdu/privilege/internal/RootManager.java` · 成员 121 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 24-24 | private | `static volatile RootManager instance(...)` |  |
| 25-25 | package | `Context context(...)` |  |
| 26-26 | package | `volatile Boolean rootAvailable(...)` |  |
| 27-27 | package | `Object lock(...)` |  |
| 28-28 | package | `Object rootProbeLock(...)` |  |
| 29-29 | package | `PersistentRootShell queryShell(...)` |  |
| 32-32 | package | `final Pattern LS_LONG_LINE(...)` |  |
| 34-42 | package | `private RootManager(...)` |  |
| 44-53 | public | `static RootManager getInstance(...)` |  |
| 55-57 | public | `static RootManager getInstance(...)` |  |
| 60-60 | public | `void setWorkingMode(...)` |  |
| 62-62 | public | `boolean autoEnableRootIfAvailable(...)` |  |
| 64-64 | public | `boolean isRootMode(...)` |  |
| 67-67 | public | `boolean isShizukuMode(...)` |  |
| 69-69 | public | `String suBinary(...)` |  |
| 77-79 | public | `boolean isRootAvailable(...)` | Blocking boolean probe kept for existing callers: {@code false} on a |
| 89-91 | public | `Boolean probeRootAvailable(...)` | Blocking tri-state probe for IO-thread callers (Settings probes): |
| 97-99 | public | `Boolean peekRootAvailable(...)` | Last definitive root status, or null if no probe has completed |
| 102-104 | public | `boolean isRootAvailableCached(...)` |  |
| 107-107 | public | `void refreshRootCache(...)` |  |
| 109-109 | public | `boolean isSilentInstallEnabled(...)` |  |
| 111-111 | public | `boolean isRootFileOpsEnabled(...)` |  |
| 113-113 | public | `boolean isRootExtractorEnabled(...)` |  |
| 116-116 | public | `static boolean isChmodModeValid(...)` |  |
| 118-118 | public | `static boolean isChownOwnerValid(...)` |  |
| 120-120 | public | `static boolean isRebootModeValid(...)` |  |
| 122-122 | public | `ShellResult execute(...)` |  |
| 124-124 | public | `ShellResult execute(...)` |  |
| 126-126 | private | `ShellResult spawnSu(...)` |  |
| 137-139 | private | `ShellResult spawnSu(...)` | Runs {@code command} as root, forwarding {@link ShellProgress} markers from |
| 150-153 | package | `ShellResult spawnSu(...)` | Runs a command, honouring a pause / cancel token while it runs. |
| 161-163 | private | `void runSignalCommand(...)` | Runs a signal command with root rights. |
| 165-165 | public | `static String[] suCommandForFs(...)` |  |
| 167-167 | package | `String[] suCommandForNs(...)` |  |
| 169-169 | package | `String[] suCommandForFs(...)` |  |
| 171-171 | public | `ShellResult executeGlobalNs(...)` |  |
| 173-173 | public | `ShellResult executeGlobalNs(...)` |  |
| 178-181 | public | `ShellResult executeGlobalNs(...)` | Runs a command in the global mount namespace with a pause / cancel token. |
| 183-183 | package | `volatile int nsWinner(...)` |  |
| 184-184 | package | `volatile boolean nsProbing(...)` |  |
| 186-186 | public | `void kickNsProbe(...)` |  |
| 188-188 | public | `boolean prefersGlobalNs(...)` |  |
| 191-191 | private | `static int parseCount(...)` |  |
| 193-193 | public | `ShellResult executeFs(...)` |  |
| 195-195 | public | `ShellResult executeFs(...)` |  |
| 200-203 | public | `ShellResult executeFs(...)` | Runs a command with a pause / cancel token attached. |
| 205-205 | public | `List<String> listFiles(...)` |  |
| 208-208 | public | `boolean exists(...)` |  |
| 210-210 | public | `boolean isDirectory(...)` |  |
| 212-212 | public | `boolean isFile(...)` |  |
| 214-214 | public | `long getFileSize(...)` |  |
| 216-216 | package | `String emulatedAlias(...)` |  |
| 218-218 | public | `String getPermissions(...)` |  |
| 220-220 | public | `String getOwner(...)` |  |
| 223-223 | public | `void chmod(...)` |  |
| 231-233 | public | `void chmodFs(...)` | chmod through the mount-namespace probe. Reading a file's mode uses |
| 235-235 | public | `void chown(...)` |  |
| 237-237 | public | `void mkdir(...)` |  |
| 239-239 | public | `void delete(...)` |  |
| 241-241 | public | `void deleteFile(...)` |  |
| 253-255 | private | `String rmProbe(...)` | Runs one {@code rm} followed by an existence probe of the same path. |
| 257-257 | public | `void rename(...)` |  |
| 268-270 | public | `void rename(...)` | Moves one path with {@code mv}, with a pause / cancel token attached. |
| 273-273 | public | `void copyFile(...)` |  |
| 275-275 | public | `void copyFilePreserving(...)` |  |
| 277-277 | public | `void copyDir(...)` |  |
| 279-279 | public | `void copyDirPreserving(...)` |  |
| 281-281 | public | `void copyAllPreserving(...)` |  |
| 283-283 | public | `void copyAllPreserving(...)` |  |
| 285-288 | public | `void copyAllPreserving(...)` |  |
| 290-290 | public | `void moveAll(...)` |  |
| 292-295 | public | `void moveAll(...)` |  |
| 297-297 | private | `boolean moveCompletedDespiteError(...)` |  |
| 299-299 | public | `List<String> deleteAll(...)` |  |
| 301-301 | public | `List<String> deleteAll(...)` |  |
| 306-309 | public | `List<String> deleteAll(...)` | Deletes a batch, with a pause / cancel token attached to the shell. |
| 312-312 | public | `List<String> deleteTree(...)` |  |
| 317-320 | public | `List<String> deleteTree(...)` | Deletes each path recursively, with a pause / cancel token attached. |
| 322-322 | public | `int countDirs(...)` |  |
| 324-324 | package | `int parseCountMarker(...)` |  |
| 326-326 | public | `FileUtils.Measure measure(...)` |  |
| 328-328 | public | `FileUtils.MeasureSet measureSet(...)` |  |
| 330-330 | package | `FileUtils.MeasureSet parseMeasureSet(...)` |  |
| 332-332 | public | `void touch(...)` |  |
| 336-336 | public | `void writeFile(...)` |  |
| 341-341 | public | `void installWithInstaller(...)` |  |
| 343-343 | package | `volatile String lastInstallWarning(...)` |  |
| 345-345 | public | `String getLastInstallWarning(...)` |  |
| 348-348 | private | `static String parseSessionId(...)` |  |
| 351-351 | public | `void uninstallSilent(...)` |  |
| 353-353 | public | `void clearAppData(...)` |  |
| 355-355 | public | `void forceStopApp(...)` |  |
| 357-357 | public | `void enableApp(...)` |  |
| 359-359 | public | `void disableApp(...)` |  |
| 362-362 | public | `List<String> getAppApkPaths(...)` |  |
| 364-364 | public | `String getAppUid(...)` |  |
| 366-366 | private | `static String findUidInDump(...)` |  |
| 368-368 | public | `List<String> getAppDataDirs(...)` |  |
| 372-372 | public | `void reboot(...)` |  |
| 379-383 | public | `static final long MAX_STAGE_BYTES(...)` |  |
| 385-385 | public | `boolean needsRootFor(...)` |  |
| 387-387 | public | `RootManager.RootEntry statEntry(...)` |  |
| 389-389 | public | `File[] listRootFilesWithStat(...)` |  |
| 391-392 | package | `record ListCacheEntry(...)` |  |
| 394-394 | package | `LruCache<String, ListCacheEntry> listCache(...)` |  |
| 395-395 | package | `final long LIST_CACHE_TTL(...)` |  |
| 396-399 | package | `final long PACKAGE_ROOT_CACHE_TTL(...)` |  |
| 401-401 | private | `static boolean isStaticSystemDir(...)` |  |
| 403-403 | private | `static boolean isPackageRootDir(...)` |  |
| 407-407 | public | `synchronized void invalidatePath(...)` |  |
| 409-409 | public | `synchronized void invalidateTree(...)` |  |
| 411-411 | private | `static String canonicalCacheKey(...)` |  |
| 413-413 | private | `static String trimTrailingSlash(...)` |  |
| 415-415 | private | `static String parentOfPath(...)` |  |
| 417-417 | public | `synchronized void invalidateListCache(...)` |  |
| 431-433 | package | `long parseLsDateTimeFlexible(...)` | Parses the date field of an {@code ls -l} line. Toybox prints several |
| 435-435 | private | `static boolean isAppDataDir(...)` |  |
| 450-452 | public | `ParcelFileDescriptor openReadPipe(...)` | Streams a root-only file into a pipe and hands out the read end. |
| 454-454 | private | `static void closeQuietly(...)` |  |
| 456-456 | public | `long streamFromRoot(...)` |  |
| 464-466 | public | `void streamToRoot(...)` | Binary-safe root write-back: streams a local staged file into |
