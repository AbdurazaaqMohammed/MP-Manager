# FileOperationsHelper — 1389L  (sha 7bd60cae3416)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java` · 成员 82 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 88-88 | public | `static final int UPDATE_MODE_REPLACE_ALL(...)` |  |
| 89-89 | public | `static final int UPDATE_MODE_UPDATE_AND_REPLACE(...)` |  |
| 90-90 | public | `static final int UPDATE_MODE_SKIP_ALL(...)` |  |
| 92-92 | package | `MainActivity context(...)` |  |
| 93-93 | package | `DialogUtil dialogUtil(...)` |  |
| 94-94 | package | `MainFilesArrayAdapter adapter(...)` |  |
| 95-95 | private | `final io.github.abdurazaaqmohammed.re.api.DexToolsFacade dex(...)` |  |
| 97-97 | private | `final DirEntryHelper dirEntries(...)` |  |
| 98-98 | private | `final TransferPlanHelper plans(...)` |  |
| 99-99 | private | `final CopyMoveEntryHelper entryOps(...)` |  |
| 100-100 | private | `final SafTransferHelper safTransfers(...)` |  |
| 101-101 | private | `final ZipStageHelper zipStaging(...)` |  |
| 102-102 | package | `FileOperationProgressHelper progress(...)` |  |
| 103-103 | package | `TransferMeasureHelper measure(...)` |  |
| 106-134 | package | `public FileOperationsHelper(...)` |  |
| 136-139 | package | `void feedback(...)` |  |
| 141-143 | package | `void feedback(...)` |  |
| 146-148 | public | `void showDexOptionsDialog(...)` |  |
| 150-152 | public | `void handleZipEntryClick(...)` |  |
| 154-156 | package | `void showActiveProgress(...)` |  |
| 157-159 | package | `void showActiveProgress(...)` |  |
| 160-162 | package | `void applyMeasure(...)` |  |
| 163-165 | package | `void dismissActiveProgress(...)` |  |
| 166-168 | package | `void advanceActiveProgress(...)` |  |
| 169-171 | package | `void completeActiveProgress(...)` |  |
| 172-174 | package | `void runWithProgress(...)` |  |
| 175-177 | package | `void runWithProgress(...)` |  |
| 178-180 | package | `void runWithProgress(...)` |  |
| 181-183 | package | `void finishActiveProgress(...)` |  |
| 184-187 | package | `ShellProgress.Listener shellProgress(...)` |  |
| 188-190 | package | `DestSizePoller newPoller(...)` |  |
| 191-193 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 194-196 | package | `TransferControl transferControl(...)` |  |
| 197-199 | package | `void checkpointTransfer(...)` |  |
| 201-203 | package | `TransferMeasureHelper.MeasureInfo measureInfo(...)` |  |
| 206-208 | public | `void copyItemsAsync(...)` |  |
| 210-212 | public | `void copyItemsToFolder(...)` |  |
| 214-216 | public | `void moveItemsToFolder(...)` |  |
| 218-220 | public | `void copyAsync(...)` |  |
| 222-224 | public | `void moveAsync(...)` |  |
| 226-228 | public | `void copy(...)` |  |
| 230-232 | public | `void copyMultiple(...)` |  |
| 234-236 | public | `void move(...)` |  |
| 238-240 | public | `void moveZipEntryWithSigning(...)` |  |
| 242-252 | private | `boolean confirmMoveSources(...)` |  |
| 254-256 | package | `boolean moveToDestination(...)` |  |
| 258-524 | package | `boolean moveToDestination(...)` |  |
| 531-549 | private | `void clearReplacedDestination(...)` | Removes whatever already sits at the planned destination, so "replace" |
| 552-554 | package | `File getUnusedDest(...)` |  |
| 555-557 | package | `boolean dirHasEntry(...)` |  |
| 558-560 | package | `void clearDirListingCache(...)` |  |
| 562-575 | private | `void syncDirTimes(...)` |  |
| 577-579 | package | `boolean copyToDestination(...)` |  |
| 581-583 | package | `boolean copyToDestination(...)` |  |
| 585-587 | package | `boolean isArchivePaneTarget(...)` |  |
| 589-591 | package | `boolean transferIntoSafPane(...)` |  |
| 593-595 | package | `boolean transferFromSafPane(...)` |  |
| 597-757 | package | `boolean copyToRegularFolder(...)` |  |
| 759-766 | private | `static long sizeOf(...)` |  |
| 768-774 | private | `static long bytesOf(...)` |  |
| 776-779 | package | `Map<Object, File> planCopies(...)` |  |
| 780-783 | package | `Map<Object, File> planMoves(...)` |  |
| 784-787 | package | `Map<Object, File> planTransfers(...)` |  |
| 788-790 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 792-794 | package | `UiPrefsPort uiPrefs(...)` |  |
| 796-798 | public | `boolean copyToZip(...)` |  |
| 800-937 | private | `boolean copyToZip(...)` |  |
| 939-947 | package | `boolean stageItemsIntoZipSession(...)` |  |
| 949-959 | package | `void stagePlainItemRecursive(...)` |  |
| 961-967 | package | `boolean shouldStageAdd(...)` |  |
| 970-1126 | private | `void performAddToZip(...)` |  |
| 1129-1148 | private | `boolean shouldAdd(...)` |  |
| 1150-1153 | private | `void markExistingForRemoval(...)` |  |
| 1156-1158 | package | `boolean copyFromZip(...)` |  |
| 1160-1162 | public | `void extractZipEntry(...)` |  |
| 1164-1279 | public | `void extractZipEntry(...)` |  |
| 1281-1283 | public | `void deleteZipEntry(...)` |  |
| 1285-1287 | public | `void deleteZipEntry(...)` |  |
| 1295-1338 | public | `void createArchiveEntry(...)` | Creates an empty file or folder inside the zip-family archive the pane is |
| 1340-1342 | public | `void extractArchive(...)` |  |
| 1345-1360 | package | `int archiveEntryCount(...)` |  |
| 1368-1387 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
