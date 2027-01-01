# FileOperationsHelper — 1023L  (sha 956c4e1eae2f)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java` · 成员 79 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 104-104 | private | `final ZipWriteHelper zipWrite(...)` |  |
| 107-136 | package | `public FileOperationsHelper(...)` |  |
| 138-141 | package | `void feedback(...)` |  |
| 143-145 | package | `void feedback(...)` |  |
| 148-150 | public | `void showDexOptionsDialog(...)` |  |
| 152-154 | public | `void handleZipEntryClick(...)` |  |
| 156-158 | package | `void showActiveProgress(...)` |  |
| 159-161 | package | `void showActiveProgress(...)` |  |
| 162-164 | package | `void applyMeasure(...)` |  |
| 165-167 | package | `void dismissActiveProgress(...)` |  |
| 168-170 | package | `void advanceActiveProgress(...)` |  |
| 171-173 | package | `void completeActiveProgress(...)` |  |
| 174-176 | package | `void runWithProgress(...)` |  |
| 177-179 | package | `void runWithProgress(...)` |  |
| 180-182 | package | `void runWithProgress(...)` |  |
| 183-185 | package | `void finishActiveProgress(...)` |  |
| 186-189 | package | `ShellProgress.Listener shellProgress(...)` |  |
| 190-192 | package | `DestSizePoller newPoller(...)` |  |
| 193-195 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 196-198 | package | `TransferControl transferControl(...)` |  |
| 199-201 | package | `void checkpointTransfer(...)` |  |
| 203-205 | package | `TransferMeasureHelper.MeasureInfo measureInfo(...)` |  |
| 208-210 | public | `void copyItemsAsync(...)` |  |
| 212-214 | public | `void copyItemsToFolder(...)` |  |
| 216-218 | public | `void moveItemsToFolder(...)` |  |
| 220-222 | public | `void copyAsync(...)` |  |
| 224-226 | public | `void moveAsync(...)` |  |
| 228-230 | public | `void copy(...)` |  |
| 232-234 | public | `void copyMultiple(...)` |  |
| 236-238 | public | `void move(...)` |  |
| 240-242 | public | `void moveZipEntryWithSigning(...)` |  |
| 244-254 | private | `boolean confirmMoveSources(...)` |  |
| 256-258 | package | `boolean moveToDestination(...)` |  |
| 260-526 | package | `boolean moveToDestination(...)` |  |
| 533-551 | private | `void clearReplacedDestination(...)` | Removes whatever already sits at the planned destination, so "replace" |
| 554-556 | package | `File getUnusedDest(...)` |  |
| 557-559 | package | `boolean dirHasEntry(...)` |  |
| 560-562 | package | `void clearDirListingCache(...)` |  |
| 564-577 | private | `void syncDirTimes(...)` |  |
| 579-581 | package | `boolean copyToDestination(...)` |  |
| 583-585 | package | `boolean copyToDestination(...)` |  |
| 587-589 | package | `boolean isArchivePaneTarget(...)` |  |
| 591-593 | package | `boolean transferIntoSafPane(...)` |  |
| 595-597 | package | `boolean transferFromSafPane(...)` |  |
| 599-759 | package | `boolean copyToRegularFolder(...)` |  |
| 761-768 | private | `static long sizeOf(...)` |  |
| 770-776 | private | `static long bytesOf(...)` |  |
| 778-781 | package | `Map<Object, File> planCopies(...)` |  |
| 782-785 | package | `Map<Object, File> planMoves(...)` |  |
| 786-789 | package | `Map<Object, File> planTransfers(...)` |  |
| 790-792 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 794-796 | package | `UiPrefsPort uiPrefs(...)` |  |
| 798-800 | public | `boolean copyToZip(...)` |  |
| 803-811 | package | `boolean stageItemsIntoZipSession(...)` |  |
| 813-823 | package | `void stagePlainItemRecursive(...)` |  |
| 825-831 | package | `boolean shouldStageAdd(...)` |  |
| 836-838 | package | `boolean copyFromZip(...)` |  |
| 840-842 | public | `void extractZipEntry(...)` |  |
| 844-959 | public | `void extractZipEntry(...)` |  |
| 961-963 | public | `void deleteZipEntry(...)` |  |
| 965-967 | public | `void deleteZipEntry(...)` |  |
| 970-972 | public | `void createArchiveEntry(...)` |  |
| 974-976 | public | `void extractArchive(...)` |  |
| 979-994 | package | `int archiveEntryCount(...)` |  |
| 1002-1021 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
