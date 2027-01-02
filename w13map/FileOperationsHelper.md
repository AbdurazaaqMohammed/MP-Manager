# FileOperationsHelper — 2667L  (sha 7cd859d0c5cc)

来源: `mp-ui/src/main/java/io/github/abdu/ui/main/FileOperationsHelper.java` · 成员 98 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 92-92 | public | `static final int UPDATE_MODE_REPLACE_ALL(...)` |  |
| 93-93 | public | `static final int UPDATE_MODE_UPDATE_AND_REPLACE(...)` |  |
| 94-94 | public | `static final int UPDATE_MODE_SKIP_ALL(...)` |  |
| 96-96 | package | `MainActivity context(...)` |  |
| 97-97 | package | `DialogUtil dialogUtil(...)` |  |
| 98-98 | package | `MainFilesArrayAdapter adapter(...)` |  |
| 99-99 | package | `FileOperationProgressHelper progress(...)` |  |
| 100-100 | package | `TransferMeasureHelper measure(...)` |  |
| 101-101 | private | `final io.github.abdu.re.api.DexToolsFacade dex(...)` |  |
| 103-103 | private | `final Map<String, String[]> dirListingCache(...)` |  |
| 105-105 | private | `volatile ProgressManager activeProgress(...)` |  |
| 107-130 | package | `public FileOperationsHelper(...)` |  |
| 132-135 | package | `void feedback(...)` |  |
| 137-139 | package | `void feedback(...)` |  |
| 141-143 | public | `void showDexOptionsDialog(...)` |  |
| 145-147 | public | `void handleZipEntryClick(...)` |  |
| 149-151 | package | `void showActiveProgress(...)` |  |
| 159-176 | package | `void showActiveProgress(...)` | Opens the dialog immediately as a spinner. The totals are filled in a |
| 179-184 | package | `void applyMeasure(...)` |  |
| 186-189 | package | `void dismissActiveProgress(...)` |  |
| 191-194 | package | `void advanceActiveProgress(...)` |  |
| 197-202 | package | `void completeActiveProgress(...)` |  |
| 204-220 | package | `void runWithProgress(...)` |  |
| 222-224 | package | `void runWithProgress(...)` |  |
| 230-249 | package | `void runWithProgress(...)` | 0 leaves it off |
| 257-261 | package | `void finishActiveProgress(...)` | Closes the dialog once the worker has stopped for good. |
| 263-263 | private | `static final int PROGRESS_COUNT_CAP(...)` |  |
| 265-265 | private | `volatile List<?> measuredItems(...)` |  |
| 266-266 | private | `volatile TransferMeasureHelper.MeasureInfo measuredInfo(...)` |  |
| 269-274 | private | `FileUtils.Measure cachedMeasure(...)` |  |
| 285-291 | package | `TransferMeasureHelper.MeasureInfo measureInfo(...)` | File and byte totals for {@code items}, computed at most once per list |
| 293-338 | private | `TransferMeasureHelper.MeasureInfo computeMeasure(...)` |  |
| 349-403 | package | `ShellProgress.Listener shellProgress(...)` | Bridges {@link ShellProgress} counters from a single elevated shell process |
| 409-417 | package | `DestSizePoller newPoller(...)` | Starts a sampler for the item currently being written, so one large file |
| 419-421 | public | `void copyItemsAsync(...)` |  |
| 424-427 | public | `void copyItemsToFolder(...)` |  |
| 430-433 | public | `void moveItemsToFolder(...)` |  |
| 435-438 | public | `void copyAsync(...)` |  |
| 440-444 | public | `void moveAsync(...)` |  |
| 446-452 | public | `void copy(...)` |  |
| 454-460 | public | `void copyMultiple(...)` |  |
| 462-486 | public | `void move(...)` |  |
| 488-528 | public | `void moveZipEntryWithSigning(...)` |  |
| 530-543 | private | `static List<String> collectPlanTargets(...)` |  |
| 545-555 | private | `boolean confirmMoveSources(...)` |  |
| 557-559 | package | `boolean moveToDestination(...)` |  |
| 561-827 | package | `boolean moveToDestination(...)` |  |
| 834-852 | private | `void clearReplacedDestination(...)` | Removes whatever already sits at the planned destination, so "replace" |
| 854-860 | private | `static long copySize(...)` |  |
| 862-868 | private | `static void deleteRecursive(...)` |  |
| 870-888 | package | `File getUnusedDest(...)` |  |
| 895-936 | package | `boolean dirHasEntry(...)` | Existence test inside one folder, backed by a single directory listing. |
| 938-940 | package | `void clearDirListingCache(...)` |  |
| 943-945 | package | `boolean copyToDestination(...)` |  |
| 947-973 | package | `boolean copyToDestination(...)` |  |
| 982-988 | package | `boolean isArchivePaneTarget(...)` | True when {@code destinationFolder} is the archive the other pane is |
| 1001-1050 | package | `boolean transferIntoSafPane(...)` | Copies (or moves) the selection into a provider-backed pane. |
| 1061-1161 | package | `boolean transferFromSafPane(...)` | Copies (or moves) provider documents out to the other pane. The plain |
| 1163-1323 | package | `boolean copyToRegularFolder(...)` |  |
| 1326-1329 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 1335-1338 | package | `TransferControl transferControl(...)` | The pause / cancel token of the live dialog, or null when there is no |
| 1345-1348 | package | `void checkpointTransfer(...)` | Safe point between two items of the plain (non-batch) loops. Without it a |
| 1350-1357 | private | `static long sizeOf(...)` |  |
| 1368-1371 | package | `Map<Object, File> planCopies(...)` | Works out where every item should land before anything is written, so all |
| 1377-1380 | package | `Map<Object, File> planMoves(...)` | Same conflict handling as {@link #planCopies} for moves, so a move offers |
| 1382-1436 | package | `Map<Object, File> planTransfers(...)` |  |
| 1438-1441 | private | `String transferLabel(...)` |  |
| 1443-1457 | private | `File resolveDestination(...)` |  |
| 1459-1482 | private | `CopyConflictDialog.Conflict describeConflict(...)` |  |
| 1484-1507 | private | `CopyConflictDialog.Conflict describeZipConflict(...)` |  |
| 1509-1521 | private | `boolean candidateExists(...)` |  |
| 1524-1527 | private | `boolean existsAt(...)` |  |
| 1529-1537 | private | `boolean isSameDirectory(...)` |  |
| 1540-1552 | private | `String getDuplicateName(...)` |  |
| 1555-1560 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 1562-1564 | package | `UiPrefsPort uiPrefs(...)` |  |
| 1566-1568 | public | `boolean copyToZip(...)` |  |
| 1570-1705 | private | `boolean copyToZip(...)` |  |
| 1707-1884 | package | `boolean stageItemsIntoZipSession(...)` |  |
| 1886-1915 | package | `void stagePlainItemRecursive(...)` |  |
| 1917-1934 | package | `boolean shouldStageAdd(...)` |  |
| 1936-1957 | private | `SignWrapper requireZipSigner(...)` |  |
| 1959-2115 | private | `void performAddToZip(...)` |  |
| 2118-2125 | private | `static boolean hasRawDescendant(...)` |  |
| 2127-2132 | private | `static String normalizeEntryPath(...)` |  |
| 2135-2157 | private | `static void addEmptyFolders(...)` |  |
| 2159-2178 | private | `boolean shouldAdd(...)` |  |
| 2180-2183 | private | `void markExistingForRemoval(...)` |  |
| 2185-2195 | private | `String summarizeItems(...)` |  |
| 2197-2228 | package | `boolean copyFromZip(...)` |  |
| 2230-2232 | public | `void extractZipEntry(...)` |  |
| 2234-2349 | public | `void extractZipEntry(...)` |  |
| 2351-2353 | public | `void deleteZipEntry(...)` |  |
| 2358-2423 | public | `void deleteZipEntry(...)` | Confirmation, prompt and progress dialogs for archive entry delete and extract. |
| 2431-2474 | public | `void createArchiveEntry(...)` | Creates an empty file or folder inside the zip-family archive the pane is |
| 2476-2620 | public | `void extractArchive(...)` |  |
| 2623-2638 | package | `int archiveEntryCount(...)` |  |
| 2646-2665 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
