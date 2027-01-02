# FileOperationsHelper — 2696L  (sha 039ee48bc2ee)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java` · 成员 102 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 93-93 | public | `static final int UPDATE_MODE_REPLACE_ALL(...)` |  |
| 94-94 | public | `static final int UPDATE_MODE_UPDATE_AND_REPLACE(...)` |  |
| 95-95 | public | `static final int UPDATE_MODE_SKIP_ALL(...)` |  |
| 97-97 | package | `MainActivity context(...)` |  |
| 98-98 | package | `DialogUtil dialogUtil(...)` |  |
| 99-99 | package | `MainFilesArrayAdapter adapter(...)` |  |
| 100-100 | package | `FileOperationProgressHelper progress(...)` |  |
| 101-101 | package | `TransferMeasureHelper measure(...)` |  |
| 102-102 | private | `final io.github.abdurazaaqmohammed.re.api.DexToolsFacade dex(...)` |  |
| 104-104 | private | `final Map<String, String[]> dirListingCache(...)` |  |
| 106-106 | private | `volatile ProgressManager activeProgress(...)` |  |
| 108-131 | package | `public FileOperationsHelper(...)` |  |
| 133-136 | package | `void feedback(...)` |  |
| 138-140 | package | `void feedback(...)` |  |
| 142-144 | public | `void showDexOptionsDialog(...)` |  |
| 146-148 | public | `void handleZipEntryClick(...)` |  |
| 150-152 | package | `void showActiveProgress(...)` |  |
| 160-177 | package | `void showActiveProgress(...)` | Opens the dialog immediately as a spinner. The totals are filled in a |
| 180-185 | package | `void applyMeasure(...)` |  |
| 187-190 | package | `void dismissActiveProgress(...)` |  |
| 192-195 | package | `void advanceActiveProgress(...)` |  |
| 198-203 | package | `void completeActiveProgress(...)` |  |
| 205-221 | package | `void runWithProgress(...)` |  |
| 223-225 | package | `void runWithProgress(...)` |  |
| 231-250 | package | `void runWithProgress(...)` | 0 leaves it off |
| 258-262 | package | `void finishActiveProgress(...)` | Closes the dialog once the worker has stopped for good. |
| 264-264 | private | `static final int PROGRESS_COUNT_CAP(...)` |  |
| 266-266 | private | `volatile List<?> measuredItems(...)` |  |
| 267-267 | private | `volatile TransferMeasureHelper.MeasureInfo measuredInfo(...)` |  |
| 269-271 | private | `FileUtils.Measure measureItems(...)` |  |
| 274-279 | private | `FileUtils.Measure cachedMeasure(...)` |  |
| 290-296 | package | `TransferMeasureHelper.MeasureInfo measureInfo(...)` | File and byte totals for {@code items}, computed at most once per list |
| 298-343 | private | `TransferMeasureHelper.MeasureInfo computeMeasure(...)` |  |
| 354-408 | package | `ShellProgress.Listener shellProgress(...)` | Bridges {@link ShellProgress} counters from a single elevated shell process |
| 414-422 | package | `DestSizePoller newPoller(...)` | Starts a sampler for the item currently being written, so one large file |
| 424-426 | public | `void copyItemsAsync(...)` |  |
| 429-432 | public | `void copyItemsToFolder(...)` |  |
| 435-438 | public | `void moveItemsToFolder(...)` |  |
| 440-443 | public | `void copyAsync(...)` |  |
| 445-449 | public | `void moveAsync(...)` |  |
| 451-457 | public | `void copy(...)` |  |
| 459-465 | public | `void copyMultiple(...)` |  |
| 467-491 | public | `void move(...)` |  |
| 493-533 | public | `void moveZipEntryWithSigning(...)` |  |
| 535-548 | private | `static List<String> collectPlanTargets(...)` |  |
| 550-560 | private | `boolean confirmMoveSources(...)` |  |
| 562-564 | package | `boolean moveToDestination(...)` |  |
| 566-832 | package | `boolean moveToDestination(...)` |  |
| 839-857 | private | `void clearReplacedDestination(...)` | Removes whatever already sits at the planned destination, so "replace" |
| 859-865 | private | `static long copySize(...)` |  |
| 867-873 | private | `static void deleteRecursive(...)` |  |
| 875-893 | package | `File getUnusedDest(...)` |  |
| 900-941 | package | `boolean dirHasEntry(...)` | Existence test inside one folder, backed by a single directory listing. |
| 943-945 | package | `void clearDirListingCache(...)` |  |
| 947-960 | private | `void syncDirTimes(...)` |  |
| 962-964 | package | `boolean copyToDestination(...)` |  |
| 966-992 | package | `boolean copyToDestination(...)` |  |
| 1001-1007 | package | `boolean isArchivePaneTarget(...)` | True when {@code destinationFolder} is the archive the other pane is |
| 1020-1069 | package | `boolean transferIntoSafPane(...)` | Copies (or moves) the selection into a provider-backed pane. |
| 1080-1180 | package | `boolean transferFromSafPane(...)` | Copies (or moves) provider documents out to the other pane. The plain |
| 1182-1342 | package | `boolean copyToRegularFolder(...)` |  |
| 1345-1348 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 1354-1357 | package | `TransferControl transferControl(...)` | The pause / cancel token of the live dialog, or null when there is no |
| 1364-1367 | package | `void checkpointTransfer(...)` | Safe point between two items of the plain (non-batch) loops. Without it a |
| 1369-1376 | private | `static long sizeOf(...)` |  |
| 1378-1384 | private | `static long bytesOf(...)` |  |
| 1394-1397 | package | `Map<Object, File> planCopies(...)` | Works out where every item should land before anything is written, so all |
| 1403-1406 | package | `Map<Object, File> planMoves(...)` | Same conflict handling as {@link #planCopies} for moves, so a move offers |
| 1408-1462 | package | `Map<Object, File> planTransfers(...)` |  |
| 1464-1467 | private | `String transferLabel(...)` |  |
| 1469-1483 | private | `File resolveDestination(...)` |  |
| 1485-1508 | private | `CopyConflictDialog.Conflict describeConflict(...)` |  |
| 1510-1533 | private | `CopyConflictDialog.Conflict describeZipConflict(...)` |  |
| 1535-1547 | private | `boolean candidateExists(...)` |  |
| 1550-1553 | private | `boolean existsAt(...)` |  |
| 1555-1563 | private | `boolean isSameDirectory(...)` |  |
| 1565-1567 | private | `String getDuplicateName(...)` |  |
| 1569-1581 | private | `String getDuplicateName(...)` |  |
| 1584-1589 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 1591-1593 | package | `UiPrefsPort uiPrefs(...)` |  |
| 1595-1597 | public | `boolean copyToZip(...)` |  |
| 1599-1734 | private | `boolean copyToZip(...)` |  |
| 1736-1913 | package | `boolean stageItemsIntoZipSession(...)` |  |
| 1915-1944 | package | `void stagePlainItemRecursive(...)` |  |
| 1946-1963 | package | `boolean shouldStageAdd(...)` |  |
| 1965-1986 | private | `SignWrapper requireZipSigner(...)` |  |
| 1988-2144 | private | `void performAddToZip(...)` |  |
| 2147-2154 | private | `static boolean hasRawDescendant(...)` |  |
| 2156-2161 | private | `static String normalizeEntryPath(...)` |  |
| 2164-2186 | private | `static void addEmptyFolders(...)` |  |
| 2188-2207 | private | `boolean shouldAdd(...)` |  |
| 2209-2212 | private | `void markExistingForRemoval(...)` |  |
| 2214-2224 | private | `String summarizeItems(...)` |  |
| 2226-2257 | package | `boolean copyFromZip(...)` |  |
| 2259-2261 | public | `void extractZipEntry(...)` |  |
| 2263-2378 | public | `void extractZipEntry(...)` |  |
| 2380-2382 | public | `void deleteZipEntry(...)` |  |
| 2387-2452 | public | `void deleteZipEntry(...)` | Confirmation, prompt and progress dialogs for archive entry delete and extract. |
| 2460-2503 | public | `void createArchiveEntry(...)` | Creates an empty file or folder inside the zip-family archive the pane is |
| 2505-2649 | public | `void extractArchive(...)` |  |
| 2652-2667 | package | `int archiveEntryCount(...)` |  |
| 2675-2694 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
