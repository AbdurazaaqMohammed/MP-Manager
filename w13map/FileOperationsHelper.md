# FileOperationsHelper — 2692L  (sha f9b97924ee99)

来源: `mp-ui/src/main/java/io/github/abdu/ui/main/FileOperationsHelper.java` · 成员 101 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 102-102 | private | `final io.github.abdu.re.api.DexToolsFacade dex(...)` |  |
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
| 270-275 | private | `FileUtils.Measure cachedMeasure(...)` |  |
| 286-292 | package | `TransferMeasureHelper.MeasureInfo measureInfo(...)` | File and byte totals for {@code items}, computed at most once per list |
| 294-339 | private | `TransferMeasureHelper.MeasureInfo computeMeasure(...)` |  |
| 350-404 | package | `ShellProgress.Listener shellProgress(...)` | Bridges {@link ShellProgress} counters from a single elevated shell process |
| 410-418 | package | `DestSizePoller newPoller(...)` | Starts a sampler for the item currently being written, so one large file |
| 420-422 | public | `void copyItemsAsync(...)` |  |
| 425-428 | public | `void copyItemsToFolder(...)` |  |
| 431-434 | public | `void moveItemsToFolder(...)` |  |
| 436-439 | public | `void copyAsync(...)` |  |
| 441-445 | public | `void moveAsync(...)` |  |
| 447-453 | public | `void copy(...)` |  |
| 455-461 | public | `void copyMultiple(...)` |  |
| 463-487 | public | `void move(...)` |  |
| 489-529 | public | `void moveZipEntryWithSigning(...)` |  |
| 531-544 | private | `static List<String> collectPlanTargets(...)` |  |
| 546-556 | private | `boolean confirmMoveSources(...)` |  |
| 558-560 | package | `boolean moveToDestination(...)` |  |
| 562-828 | package | `boolean moveToDestination(...)` |  |
| 835-853 | private | `void clearReplacedDestination(...)` | Removes whatever already sits at the planned destination, so "replace" |
| 855-861 | private | `static long copySize(...)` |  |
| 863-869 | private | `static void deleteRecursive(...)` |  |
| 871-889 | package | `File getUnusedDest(...)` |  |
| 896-937 | package | `boolean dirHasEntry(...)` | Existence test inside one folder, backed by a single directory listing. |
| 939-941 | package | `void clearDirListingCache(...)` |  |
| 943-956 | private | `void syncDirTimes(...)` |  |
| 958-960 | package | `boolean copyToDestination(...)` |  |
| 962-988 | package | `boolean copyToDestination(...)` |  |
| 997-1003 | package | `boolean isArchivePaneTarget(...)` | True when {@code destinationFolder} is the archive the other pane is |
| 1016-1065 | package | `boolean transferIntoSafPane(...)` | Copies (or moves) the selection into a provider-backed pane. |
| 1076-1176 | package | `boolean transferFromSafPane(...)` | Copies (or moves) provider documents out to the other pane. The plain |
| 1178-1338 | package | `boolean copyToRegularFolder(...)` |  |
| 1341-1344 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 1350-1353 | package | `TransferControl transferControl(...)` | The pause / cancel token of the live dialog, or null when there is no |
| 1360-1363 | package | `void checkpointTransfer(...)` | Safe point between two items of the plain (non-batch) loops. Without it a |
| 1365-1372 | private | `static long sizeOf(...)` |  |
| 1374-1380 | private | `static long bytesOf(...)` |  |
| 1390-1393 | package | `Map<Object, File> planCopies(...)` | Works out where every item should land before anything is written, so all |
| 1399-1402 | package | `Map<Object, File> planMoves(...)` | Same conflict handling as {@link #planCopies} for moves, so a move offers |
| 1404-1458 | package | `Map<Object, File> planTransfers(...)` |  |
| 1460-1463 | private | `String transferLabel(...)` |  |
| 1465-1479 | private | `File resolveDestination(...)` |  |
| 1481-1504 | private | `CopyConflictDialog.Conflict describeConflict(...)` |  |
| 1506-1529 | private | `CopyConflictDialog.Conflict describeZipConflict(...)` |  |
| 1531-1543 | private | `boolean candidateExists(...)` |  |
| 1546-1549 | private | `boolean existsAt(...)` |  |
| 1551-1559 | private | `boolean isSameDirectory(...)` |  |
| 1561-1563 | private | `String getDuplicateName(...)` |  |
| 1565-1577 | private | `String getDuplicateName(...)` |  |
| 1580-1585 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 1587-1589 | package | `UiPrefsPort uiPrefs(...)` |  |
| 1591-1593 | public | `boolean copyToZip(...)` |  |
| 1595-1730 | private | `boolean copyToZip(...)` |  |
| 1732-1909 | package | `boolean stageItemsIntoZipSession(...)` |  |
| 1911-1940 | package | `void stagePlainItemRecursive(...)` |  |
| 1942-1959 | package | `boolean shouldStageAdd(...)` |  |
| 1961-1982 | private | `SignWrapper requireZipSigner(...)` |  |
| 1984-2140 | private | `void performAddToZip(...)` |  |
| 2143-2150 | private | `static boolean hasRawDescendant(...)` |  |
| 2152-2157 | private | `static String normalizeEntryPath(...)` |  |
| 2160-2182 | private | `static void addEmptyFolders(...)` |  |
| 2184-2203 | private | `boolean shouldAdd(...)` |  |
| 2205-2208 | private | `void markExistingForRemoval(...)` |  |
| 2210-2220 | private | `String summarizeItems(...)` |  |
| 2222-2253 | package | `boolean copyFromZip(...)` |  |
| 2255-2257 | public | `void extractZipEntry(...)` |  |
| 2259-2374 | public | `void extractZipEntry(...)` |  |
| 2376-2378 | public | `void deleteZipEntry(...)` |  |
| 2383-2448 | public | `void deleteZipEntry(...)` | Confirmation, prompt and progress dialogs for archive entry delete and extract. |
| 2456-2499 | public | `void createArchiveEntry(...)` | Creates an empty file or folder inside the zip-family archive the pane is |
| 2501-2645 | public | `void extractArchive(...)` |  |
| 2648-2663 | package | `int archiveEntryCount(...)` |  |
| 2671-2690 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
