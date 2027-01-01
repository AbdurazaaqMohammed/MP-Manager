# FileOperationsHelper — 458L  (sha 11d37f3097a7)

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
| 105-105 | private | `final ZipExtractHelper zipExtract(...)` |  |
| 106-106 | private | `final CopyMoveCoreHelper coreOps(...)` |  |
| 109-140 | package | `public FileOperationsHelper(...)` |  |
| 142-145 | package | `void feedback(...)` |  |
| 147-149 | package | `void feedback(...)` |  |
| 152-154 | public | `void showDexOptionsDialog(...)` |  |
| 156-158 | public | `void handleZipEntryClick(...)` |  |
| 160-162 | package | `void showActiveProgress(...)` |  |
| 163-165 | package | `void showActiveProgress(...)` |  |
| 166-168 | package | `void applyMeasure(...)` |  |
| 169-171 | package | `void dismissActiveProgress(...)` |  |
| 172-174 | package | `void advanceActiveProgress(...)` |  |
| 175-177 | package | `void completeActiveProgress(...)` |  |
| 178-180 | package | `void runWithProgress(...)` |  |
| 181-183 | package | `void runWithProgress(...)` |  |
| 184-186 | package | `void runWithProgress(...)` |  |
| 187-189 | package | `void finishActiveProgress(...)` |  |
| 190-193 | package | `ShellProgress.Listener shellProgress(...)` |  |
| 194-196 | package | `DestSizePoller newPoller(...)` |  |
| 197-199 | package | `FileUtils.TransferListener transferListener(...)` |  |
| 200-202 | package | `TransferControl transferControl(...)` |  |
| 203-205 | package | `void checkpointTransfer(...)` |  |
| 207-209 | package | `TransferMeasureHelper.MeasureInfo measureInfo(...)` |  |
| 212-214 | public | `void copyItemsAsync(...)` |  |
| 216-218 | public | `void copyItemsToFolder(...)` |  |
| 220-222 | public | `void moveItemsToFolder(...)` |  |
| 224-226 | public | `void copyAsync(...)` |  |
| 228-230 | public | `void moveAsync(...)` |  |
| 232-234 | public | `void copy(...)` |  |
| 236-238 | public | `void copyMultiple(...)` |  |
| 240-242 | public | `void move(...)` |  |
| 244-246 | public | `void moveZipEntryWithSigning(...)` |  |
| 249-251 | package | `boolean moveToDestination(...)` |  |
| 253-255 | package | `boolean moveToDestination(...)` |  |
| 258-260 | package | `File getUnusedDest(...)` |  |
| 261-263 | package | `boolean dirHasEntry(...)` |  |
| 264-266 | package | `void clearDirListingCache(...)` |  |
| 268-270 | package | `boolean copyToRegularFolder(...)` |  |
| 272-285 | private | `void syncDirTimes(...)` |  |
| 287-289 | package | `boolean copyToDestination(...)` |  |
| 291-293 | package | `boolean copyToDestination(...)` |  |
| 295-297 | package | `boolean isArchivePaneTarget(...)` |  |
| 299-301 | package | `boolean transferIntoSafPane(...)` |  |
| 303-305 | package | `boolean transferFromSafPane(...)` |  |
| 308-315 | private | `static long sizeOf(...)` |  |
| 317-323 | private | `static long bytesOf(...)` |  |
| 325-328 | package | `Map<Object, File> planCopies(...)` |  |
| 329-332 | package | `Map<Object, File> planMoves(...)` |  |
| 333-336 | package | `Map<Object, File> planTransfers(...)` |  |
| 337-339 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 341-343 | package | `UiPrefsPort uiPrefs(...)` |  |
| 345-347 | public | `boolean copyToZip(...)` |  |
| 350-358 | package | `boolean stageItemsIntoZipSession(...)` |  |
| 360-370 | package | `void stagePlainItemRecursive(...)` |  |
| 372-378 | package | `boolean shouldStageAdd(...)` |  |
| 383-385 | package | `boolean copyFromZip(...)` |  |
| 387-389 | public | `void extractZipEntry(...)` |  |
| 392-394 | public | `void extractZipEntry(...)` |  |
| 396-398 | public | `void deleteZipEntry(...)` |  |
| 400-402 | public | `void deleteZipEntry(...)` |  |
| 405-407 | public | `void createArchiveEntry(...)` |  |
| 409-411 | public | `void extractArchive(...)` |  |
| 414-429 | package | `int archiveEntryCount(...)` |  |
| 437-456 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
