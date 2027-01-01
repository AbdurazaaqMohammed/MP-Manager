# FileOperationsHelper — 2074L  (sha ab41972dd383)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java` · 成员 87 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 88-88 | public | `static final int UPDATE_MODE_REPLACE_ALL(...)` |  |
| 89-89 | public | `static final int UPDATE_MODE_UPDATE_AND_REPLACE(...)` |  |
| 90-90 | public | `static final int UPDATE_MODE_SKIP_ALL(...)` |  |
| 92-92 | package | `MainActivity context(...)` |  |
| 93-93 | private | `final DialogUtil dialogUtil(...)` |  |
| 94-94 | package | `MainFilesArrayAdapter adapter(...)` |  |
| 95-95 | private | `final io.github.abdurazaaqmohammed.re.api.DexToolsFacade dex(...)` |  |
| 97-97 | private | `final DirEntryHelper dirEntries(...)` |  |
| 98-98 | private | `final FileOperationProgressHelper progress(...)` |  |
| 99-99 | private | `final TransferMeasureHelper measure(...)` |  |
| 102-126 | package | `public FileOperationsHelper(...)` |  |
| 128-131 | package | `void feedback(...)` |  |
| 133-135 | private | `void feedback(...)` |  |
| 138-140 | public | `void showDexOptionsDialog(...)` |  |
| 142-144 | public | `void handleZipEntryClick(...)` |  |
| 146-148 | package | `void showActiveProgress(...)` |  |
| 149-151 | package | `void showActiveProgress(...)` |  |
| 152-154 | package | `void applyMeasure(...)` |  |
| 155-157 | package | `void dismissActiveProgress(...)` |  |
| 158-160 | package | `void advanceActiveProgress(...)` |  |
| 161-163 | package | `void completeActiveProgress(...)` |  |
| 164-166 | package | `void runWithProgress(...)` |  |
| 167-169 | package | `void runWithProgress(...)` |  |
| 170-172 | package | `void runWithProgress(...)` |  |
| 173-175 | package | `void finishActiveProgress(...)` |  |
| 176-179 | package | `ShellProgress.Listener shellProgress(...)` |  |
| 180-182 | package | `DestSizePoller newPoller(...)` |  |
| 183-185 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 186-188 | package | `TransferControl transferControl(...)` |  |
| 189-191 | package | `void checkpointTransfer(...)` |  |
| 193-195 | package | `TransferMeasureHelper.MeasureInfo measureInfo(...)` |  |
| 198-200 | public | `void copyItemsAsync(...)` |  |
| 203-206 | public | `void copyItemsToFolder(...)` |  |
| 209-212 | public | `void moveItemsToFolder(...)` |  |
| 214-217 | public | `void copyAsync(...)` |  |
| 219-223 | public | `void moveAsync(...)` |  |
| 225-231 | public | `void copy(...)` |  |
| 233-239 | public | `void copyMultiple(...)` |  |
| 241-265 | public | `void move(...)` |  |
| 267-307 | public | `void moveZipEntryWithSigning(...)` |  |
| 310-320 | private | `boolean confirmMoveSources(...)` |  |
| 322-324 | private | `boolean moveToDestination(...)` |  |
| 326-592 | private | `boolean moveToDestination(...)` |  |
| 599-617 | private | `void clearReplacedDestination(...)` | Removes whatever already sits at the planned destination, so "replace" |
| 620-622 | package | `File getUnusedDest(...)` |  |
| 623-625 | package | `boolean dirHasEntry(...)` |  |
| 626-628 | package | `void clearDirListingCache(...)` |  |
| 630-643 | private | `void syncDirTimes(...)` |  |
| 645-647 | private | `boolean copyToDestination(...)` |  |
| 649-675 | private | `boolean copyToDestination(...)` |  |
| 684-690 | private | `boolean isArchivePaneTarget(...)` | True when {@code destinationFolder} is the archive the other pane is |
| 703-752 | private | `boolean transferIntoSafPane(...)` | Copies (or moves) the selection into a provider-backed pane. |
| 763-863 | private | `boolean transferFromSafPane(...)` | Copies (or moves) provider documents out to the other pane. The plain |
| 865-1025 | private | `boolean copyToRegularFolder(...)` |  |
| 1027-1034 | private | `static long sizeOf(...)` |  |
| 1036-1042 | private | `static long bytesOf(...)` |  |
| 1052-1055 | private | `Map<Object, File> planCopies(...)` | Works out where every item should land before anything is written, so all |
| 1061-1064 | private | `Map<Object, File> planMoves(...)` | Same conflict handling as {@link #planCopies} for moves, so a move offers |
| 1066-1120 | private | `Map<Object, File> planTransfers(...)` |  |
| 1122-1125 | private | `String transferLabel(...)` |  |
| 1127-1141 | private | `File resolveDestination(...)` |  |
| 1143-1166 | private | `CopyConflictDialog.Conflict describeConflict(...)` |  |
| 1168-1191 | private | `CopyConflictDialog.Conflict describeZipConflict(...)` |  |
| 1193-1205 | private | `boolean candidateExists(...)` |  |
| 1208-1211 | private | `boolean existsAt(...)` |  |
| 1213-1221 | private | `boolean isSameDirectory(...)` |  |
| 1223-1225 | private | `String getDuplicateName(...)` |  |
| 1227-1239 | private | `String getDuplicateName(...)` |  |
| 1242-1247 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 1249-1251 | private | `static UiPrefsPort uiPrefs(...)` |  |
| 1253-1255 | public | `boolean copyToZip(...)` |  |
| 1257-1394 | private | `boolean copyToZip(...)` |  |
| 1396-1573 | private | `boolean stageItemsIntoZipSession(...)` |  |
| 1575-1604 | private | `void stagePlainItemRecursive(...)` |  |
| 1606-1623 | private | `boolean shouldStageAdd(...)` |  |
| 1626-1782 | private | `void performAddToZip(...)` |  |
| 1785-1804 | private | `boolean shouldAdd(...)` |  |
| 1806-1809 | private | `void markExistingForRemoval(...)` |  |
| 1812-1843 | private | `boolean copyFromZip(...)` |  |
| 1845-1847 | public | `void extractZipEntry(...)` |  |
| 1849-1964 | public | `void extractZipEntry(...)` |  |
| 1966-1968 | public | `void deleteZipEntry(...)` |  |
| 1970-1972 | public | `void deleteZipEntry(...)` |  |
| 1980-2023 | public | `void createArchiveEntry(...)` | Creates an empty file or folder inside the zip-family archive the pane is |
| 2025-2027 | public | `void extractArchive(...)` |  |
| 2030-2045 | package | `int archiveEntryCount(...)` |  |
| 2053-2072 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
