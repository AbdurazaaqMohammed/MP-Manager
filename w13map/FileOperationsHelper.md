# FileOperationsHelper — 1465L  (sha 6e0ec84599a3)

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
| 102-102 | private | `final FileOperationProgressHelper progress(...)` |  |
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
| 211-214 | public | `void copyItemsToFolder(...)` |  |
| 217-220 | public | `void moveItemsToFolder(...)` |  |
| 222-225 | public | `void copyAsync(...)` |  |
| 227-231 | public | `void moveAsync(...)` |  |
| 233-239 | public | `void copy(...)` |  |
| 241-247 | public | `void copyMultiple(...)` |  |
| 249-273 | public | `void move(...)` |  |
| 275-315 | public | `void moveZipEntryWithSigning(...)` |  |
| 318-328 | private | `boolean confirmMoveSources(...)` |  |
| 330-332 | private | `boolean moveToDestination(...)` |  |
| 334-600 | private | `boolean moveToDestination(...)` |  |
| 607-625 | private | `void clearReplacedDestination(...)` | Removes whatever already sits at the planned destination, so "replace" |
| 628-630 | package | `File getUnusedDest(...)` |  |
| 631-633 | package | `boolean dirHasEntry(...)` |  |
| 634-636 | package | `void clearDirListingCache(...)` |  |
| 638-651 | private | `void syncDirTimes(...)` |  |
| 653-655 | package | `boolean copyToDestination(...)` |  |
| 657-659 | package | `boolean copyToDestination(...)` |  |
| 661-663 | package | `boolean isArchivePaneTarget(...)` |  |
| 665-667 | package | `boolean transferIntoSafPane(...)` |  |
| 669-671 | package | `boolean transferFromSafPane(...)` |  |
| 673-833 | package | `boolean copyToRegularFolder(...)` |  |
| 835-842 | private | `static long sizeOf(...)` |  |
| 844-850 | private | `static long bytesOf(...)` |  |
| 852-855 | package | `Map<Object, File> planCopies(...)` |  |
| 856-859 | package | `Map<Object, File> planMoves(...)` |  |
| 860-863 | package | `Map<Object, File> planTransfers(...)` |  |
| 864-866 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 868-870 | package | `UiPrefsPort uiPrefs(...)` |  |
| 872-874 | public | `boolean copyToZip(...)` |  |
| 876-1013 | private | `boolean copyToZip(...)` |  |
| 1015-1023 | package | `boolean stageItemsIntoZipSession(...)` |  |
| 1025-1035 | package | `void stagePlainItemRecursive(...)` |  |
| 1037-1043 | package | `boolean shouldStageAdd(...)` |  |
| 1046-1202 | private | `void performAddToZip(...)` |  |
| 1205-1224 | private | `boolean shouldAdd(...)` |  |
| 1226-1229 | private | `void markExistingForRemoval(...)` |  |
| 1232-1234 | package | `boolean copyFromZip(...)` |  |
| 1236-1238 | public | `void extractZipEntry(...)` |  |
| 1240-1355 | public | `void extractZipEntry(...)` |  |
| 1357-1359 | public | `void deleteZipEntry(...)` |  |
| 1361-1363 | public | `void deleteZipEntry(...)` |  |
| 1371-1414 | public | `void createArchiveEntry(...)` | Creates an empty file or folder inside the zip-family archive the pane is |
| 1416-1418 | public | `void extractArchive(...)` |  |
| 1421-1436 | package | `int archiveEntryCount(...)` |  |
| 1444-1463 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
