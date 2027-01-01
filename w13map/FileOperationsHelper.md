# FileOperationsHelper — 913L  (sha 58a90f74bc52)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java` · 成员 80 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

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
| 105-105 | private | `final ZipExtractHelper zipExtract(...)` |  |
| 108-138 | package | `public FileOperationsHelper(...)` |  |
| 140-143 | package | `void feedback(...)` |  |
| 145-147 | package | `void feedback(...)` |  |
| 150-152 | public | `void showDexOptionsDialog(...)` |  |
| 154-156 | public | `void handleZipEntryClick(...)` |  |
| 158-160 | package | `void showActiveProgress(...)` |  |
| 161-163 | package | `void showActiveProgress(...)` |  |
| 164-166 | package | `void applyMeasure(...)` |  |
| 167-169 | package | `void dismissActiveProgress(...)` |  |
| 170-172 | package | `void advanceActiveProgress(...)` |  |
| 173-175 | package | `void completeActiveProgress(...)` |  |
| 176-178 | package | `void runWithProgress(...)` |  |
| 179-181 | package | `void runWithProgress(...)` |  |
| 182-184 | package | `void runWithProgress(...)` |  |
| 185-187 | package | `void finishActiveProgress(...)` |  |
| 188-191 | package | `ShellProgress.Listener shellProgress(...)` |  |
| 192-194 | package | `DestSizePoller newPoller(...)` |  |
| 195-197 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 198-200 | package | `TransferControl transferControl(...)` |  |
| 201-203 | package | `void checkpointTransfer(...)` |  |
| 205-207 | package | `TransferMeasureHelper.MeasureInfo measureInfo(...)` |  |
| 210-212 | public | `void copyItemsAsync(...)` |  |
| 214-216 | public | `void copyItemsToFolder(...)` |  |
| 218-220 | public | `void moveItemsToFolder(...)` |  |
| 222-224 | public | `void copyAsync(...)` |  |
| 226-228 | public | `void moveAsync(...)` |  |
| 230-232 | public | `void copy(...)` |  |
| 234-236 | public | `void copyMultiple(...)` |  |
| 238-240 | public | `void move(...)` |  |
| 242-244 | public | `void moveZipEntryWithSigning(...)` |  |
| 246-256 | private | `boolean confirmMoveSources(...)` |  |
| 258-260 | package | `boolean moveToDestination(...)` |  |
| 262-528 | package | `boolean moveToDestination(...)` |  |
| 535-553 | private | `void clearReplacedDestination(...)` | Removes whatever already sits at the planned destination, so "replace" |
| 556-558 | package | `File getUnusedDest(...)` |  |
| 559-561 | package | `boolean dirHasEntry(...)` |  |
| 562-564 | package | `void clearDirListingCache(...)` |  |
| 566-579 | private | `void syncDirTimes(...)` |  |
| 581-583 | package | `boolean copyToDestination(...)` |  |
| 585-587 | package | `boolean copyToDestination(...)` |  |
| 589-591 | package | `boolean isArchivePaneTarget(...)` |  |
| 593-595 | package | `boolean transferIntoSafPane(...)` |  |
| 597-599 | package | `boolean transferFromSafPane(...)` |  |
| 601-761 | package | `boolean copyToRegularFolder(...)` |  |
| 763-770 | private | `static long sizeOf(...)` |  |
| 772-778 | private | `static long bytesOf(...)` |  |
| 780-783 | package | `Map<Object, File> planCopies(...)` |  |
| 784-787 | package | `Map<Object, File> planMoves(...)` |  |
| 788-791 | package | `Map<Object, File> planTransfers(...)` |  |
| 792-794 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 796-798 | package | `UiPrefsPort uiPrefs(...)` |  |
| 800-802 | public | `boolean copyToZip(...)` |  |
| 805-813 | package | `boolean stageItemsIntoZipSession(...)` |  |
| 815-825 | package | `void stagePlainItemRecursive(...)` |  |
| 827-833 | package | `boolean shouldStageAdd(...)` |  |
| 838-840 | package | `boolean copyFromZip(...)` |  |
| 842-844 | public | `void extractZipEntry(...)` |  |
| 847-849 | public | `void extractZipEntry(...)` |  |
| 851-853 | public | `void deleteZipEntry(...)` |  |
| 855-857 | public | `void deleteZipEntry(...)` |  |
| 860-862 | public | `void createArchiveEntry(...)` |  |
| 864-866 | public | `void extractArchive(...)` |  |
| 869-884 | package | `int archiveEntryCount(...)` |  |
| 892-911 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
