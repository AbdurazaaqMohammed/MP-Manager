# FileOperationsHelper — 1825L  (sha 2067476a27c6)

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
| 100-100 | private | `final FileOperationProgressHelper progress(...)` |  |
| 101-101 | package | `TransferMeasureHelper measure(...)` |  |
| 104-130 | package | `public FileOperationsHelper(...)` |  |
| 132-135 | package | `void feedback(...)` |  |
| 137-139 | package | `void feedback(...)` |  |
| 142-144 | public | `void showDexOptionsDialog(...)` |  |
| 146-148 | public | `void handleZipEntryClick(...)` |  |
| 150-152 | package | `void showActiveProgress(...)` |  |
| 153-155 | package | `void showActiveProgress(...)` |  |
| 156-158 | package | `void applyMeasure(...)` |  |
| 159-161 | package | `void dismissActiveProgress(...)` |  |
| 162-164 | package | `void advanceActiveProgress(...)` |  |
| 165-167 | package | `void completeActiveProgress(...)` |  |
| 168-170 | package | `void runWithProgress(...)` |  |
| 171-173 | package | `void runWithProgress(...)` |  |
| 174-176 | package | `void runWithProgress(...)` |  |
| 177-179 | package | `void finishActiveProgress(...)` |  |
| 180-183 | package | `ShellProgress.Listener shellProgress(...)` |  |
| 184-186 | package | `DestSizePoller newPoller(...)` |  |
| 187-189 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 190-192 | package | `TransferControl transferControl(...)` |  |
| 193-195 | package | `void checkpointTransfer(...)` |  |
| 197-199 | package | `TransferMeasureHelper.MeasureInfo measureInfo(...)` |  |
| 202-204 | public | `void copyItemsAsync(...)` |  |
| 207-210 | public | `void copyItemsToFolder(...)` |  |
| 213-216 | public | `void moveItemsToFolder(...)` |  |
| 218-221 | public | `void copyAsync(...)` |  |
| 223-227 | public | `void moveAsync(...)` |  |
| 229-235 | public | `void copy(...)` |  |
| 237-243 | public | `void copyMultiple(...)` |  |
| 245-269 | public | `void move(...)` |  |
| 271-311 | public | `void moveZipEntryWithSigning(...)` |  |
| 314-324 | private | `boolean confirmMoveSources(...)` |  |
| 326-328 | private | `boolean moveToDestination(...)` |  |
| 330-596 | private | `boolean moveToDestination(...)` |  |
| 603-621 | private | `void clearReplacedDestination(...)` | Removes whatever already sits at the planned destination, so "replace" |
| 624-626 | package | `File getUnusedDest(...)` |  |
| 627-629 | package | `boolean dirHasEntry(...)` |  |
| 630-632 | package | `void clearDirListingCache(...)` |  |
| 634-647 | private | `void syncDirTimes(...)` |  |
| 649-651 | package | `boolean copyToDestination(...)` |  |
| 653-655 | package | `boolean copyToDestination(...)` |  |
| 657-659 | package | `boolean isArchivePaneTarget(...)` |  |
| 672-721 | package | `boolean transferIntoSafPane(...)` | Copies (or moves) the selection into a provider-backed pane. |
| 732-832 | package | `boolean transferFromSafPane(...)` | Copies (or moves) provider documents out to the other pane. The plain |
| 834-994 | package | `boolean copyToRegularFolder(...)` |  |
| 996-1003 | private | `static long sizeOf(...)` |  |
| 1005-1011 | private | `static long bytesOf(...)` |  |
| 1013-1016 | package | `Map<Object, File> planCopies(...)` |  |
| 1017-1020 | package | `Map<Object, File> planMoves(...)` |  |
| 1021-1024 | package | `Map<Object, File> planTransfers(...)` |  |
| 1025-1027 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 1029-1031 | package | `UiPrefsPort uiPrefs(...)` |  |
| 1033-1035 | public | `boolean copyToZip(...)` |  |
| 1037-1174 | private | `boolean copyToZip(...)` |  |
| 1176-1353 | private | `boolean stageItemsIntoZipSession(...)` |  |
| 1355-1384 | private | `void stagePlainItemRecursive(...)` |  |
| 1386-1403 | private | `boolean shouldStageAdd(...)` |  |
| 1406-1562 | private | `void performAddToZip(...)` |  |
| 1565-1584 | private | `boolean shouldAdd(...)` |  |
| 1586-1589 | private | `void markExistingForRemoval(...)` |  |
| 1592-1594 | package | `boolean copyFromZip(...)` |  |
| 1596-1598 | public | `void extractZipEntry(...)` |  |
| 1600-1715 | public | `void extractZipEntry(...)` |  |
| 1717-1719 | public | `void deleteZipEntry(...)` |  |
| 1721-1723 | public | `void deleteZipEntry(...)` |  |
| 1731-1774 | public | `void createArchiveEntry(...)` | Creates an empty file or folder inside the zip-family archive the pane is |
| 1776-1778 | public | `void extractArchive(...)` |  |
| 1781-1796 | package | `int archiveEntryCount(...)` |  |
| 1804-1823 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
