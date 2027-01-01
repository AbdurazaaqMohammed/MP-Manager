# FileOperationsHelper — 615L  (sha 15330dbc1641)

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
| 268-281 | private | `void syncDirTimes(...)` |  |
| 283-285 | package | `boolean copyToDestination(...)` |  |
| 287-289 | package | `boolean copyToDestination(...)` |  |
| 291-293 | package | `boolean isArchivePaneTarget(...)` |  |
| 295-297 | package | `boolean transferIntoSafPane(...)` |  |
| 299-301 | package | `boolean transferFromSafPane(...)` |  |
| 303-463 | package | `boolean copyToRegularFolder(...)` |  |
| 465-472 | private | `static long sizeOf(...)` |  |
| 474-480 | private | `static long bytesOf(...)` |  |
| 482-485 | package | `Map<Object, File> planCopies(...)` |  |
| 486-489 | package | `Map<Object, File> planMoves(...)` |  |
| 490-493 | package | `Map<Object, File> planTransfers(...)` |  |
| 494-496 | package | `FileUtils.ConflictStyle conflictStyle(...)` |  |
| 498-500 | package | `UiPrefsPort uiPrefs(...)` |  |
| 502-504 | public | `boolean copyToZip(...)` |  |
| 507-515 | package | `boolean stageItemsIntoZipSession(...)` |  |
| 517-527 | package | `void stagePlainItemRecursive(...)` |  |
| 529-535 | package | `boolean shouldStageAdd(...)` |  |
| 540-542 | package | `boolean copyFromZip(...)` |  |
| 544-546 | public | `void extractZipEntry(...)` |  |
| 549-551 | public | `void extractZipEntry(...)` |  |
| 553-555 | public | `void deleteZipEntry(...)` |  |
| 557-559 | public | `void deleteZipEntry(...)` |  |
| 562-564 | public | `void createArchiveEntry(...)` |  |
| 566-568 | public | `void extractArchive(...)` |  |
| 571-586 | package | `int archiveEntryCount(...)` |  |
| 594-613 | package | `long archiveUncompressedSize(...)` | Total uncompressed size the extraction will write, so the dialog can show |
