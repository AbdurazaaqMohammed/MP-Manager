# MainFilesArrayAdapter — 523L  (sha d7ce22684b38)

来源: `mp-ui/src/main/java/io/github/abdu/ui/files/MainFilesArrayAdapter.java` · 成员 118 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 57-59 | package | `FolderPinsPort folderPins(...)` |  |
| 63-63 | package | `MainActivity context(...)` |  |
| 64-64 | public | `final Object[] values(...)` |  |
| 65-65 | public | `final boolean isInZip(...)` |  |
| 66-66 | public | `final String currentZipPath(...)` |  |
| 72-72 | public | `final boolean archiveMutable(...)` | True when the browsed archive is a zip-family container whose entries can |
| 73-73 | package | `boolean isSearchResultsMode(...)` |  |
| 74-74 | public | `void setSearchResultsMode(...)` |  |
| 75-75 | public | `boolean isSearchResultsMode(...)` |  |
| 76-77 | public | `final boolean pane1(...)` |  |
| 78-78 | private | `final UIHelper uiHelper(...)` |  |
| 79-79 | package | `FileIconLoader iconLoader(...)` |  |
| 80-80 | private | `final ApkManifestEditor manifestEditor(...)` |  |
| 81-81 | package | `ChecksumDialogs checksumDialogs(...)` |  |
| 82-82 | package | `ArchiveIntegrityDialog archiveIntegrityDialog(...)` |  |
| 83-83 | package | `FilePropertiesDialog propertiesDialog(...)` |  |
| 84-84 | package | `FileOperationsHelper fileOps(...)` |  |
| 85-85 | public | `FileOperationsHelper getFileOperations(...)` |  |
| 86-86 | package | `ApkToolsHandler apkTools(...)` |  |
| 87-87 | package | `CommandHelper commandHelper(...)` |  |
| 88-88 | package | `BatchImageTools batchImages(...)` |  |
| 89-89 | package | `FileOpener fileOpener(...)` |  |
| 90-90 | public | `FileOpener getFileOpener(...)` |  |
| 91-91 | package | `EntryDialogs entryDialogs(...)` |  |
| 92-92 | package | `ListPrefsPort listPrefs(...)` |  |
| 95-95 | package | `FileRowStyle rowStyle(...)` |  |
| 97-97 | package | `Map<String, Boolean> dirMemo(...)` |  |
| 98-98 | package | `Set<String> pinnedFolders(...)` |  |
| 99-99 | public | `void setMultiSelectMode(...)` |  |
| 100-100 | package | `boolean isMultiSelectMode(...)` |  |
| 101-101 | public | `boolean isMultiSelectMode(...)` |  |
| 102-102 | public | `final Set<Integer> selectedPositions(...)` |  |
| 103-103 | private | `Integer rangeStartPosition(...)` |  |
| 104-112 | public | `void restoreSelection(...)` |  |
| 115-117 | package | `Set<Integer> sanitizeSelectionPositions(...)` |  |
| 121-121 | package | `final Set<Integer> positions(...)` |  |
| 122-122 | package | `final Set<Integer> otherPanePositions(...)` |  |
| 124-127 | package | ` MenuSelectionSnapshot(...)` |  |
| 132-132 | package | `File upFile(...)` |  |
| 133-133 | package | `File upZipFile(...)` |  |
| 134-134 | package | `String upZipPath(...)` |  |
| 136-136 | public | `File getUpZipFile(...)` |  |
| 139-139 | public | `boolean goUp(...)` |  |
| 141-141 | public | `boolean goUpOnBack(...)` |  |
| 144-146 | public | `boolean goUp(...)` |  |
| 149-151 | public | `boolean isUpRow(...)` |  |
| 153-153 | package | `final int GREEN_NAME(...)` |  |
| 155-155 | public | `int findPositionByName(...)` |  |
| 157-157 | private | `static Object[] getNewValues(...)` |  |
| 161-163 | public | `File[] getShownFiles(...)` |  |
| 172-174 | private | `boolean isDir(...)` | Directory test that also works for root-only paths. A plain |
| 181-183 | package | `boolean isSymlink(...)` | Symlink detection for the row badge. Shizuku listings carry the flag |
| 187-190 | package | `public MainFilesArrayAdapter(...)` |  |
| 192-296 | package | `public MainFilesArrayAdapter(...)` |  |
| 298-298 | package | `void feedback(...)` |  |
| 300-302 | package | `void feedback(...)` |  |
| 305-307 | public | `void reloadDisplayPrefs(...)` |  |
| 310-312 | public | `void cancelIconLoader(...)` |  |
| 315-315 | public | `void openWithForFile(...)` |  |
| 318-320 | public | `void openWithForFile(...)` |  |
| 323-323 | public | `int getItemCount(...)` |  |
| 325-325 | public | `Object getItem(...)` |  |
| 328-328 | package | `final TextView fileNameView, fileDateView(...)` |  |
| 329-329 | package | `final ImageView fileIconView, appBadgeView, pinView(...)` |  |
| 330-330 | package | `final int defaultNameColor(...)` |  |
| 332-332 | package | `int appliedBackgroundColor(...)` |  |
| 333-333 | package | `View.OnClickListener boundClickListener(...)` |  |
| 334-334 | package | `View.OnLongClickListener boundLongClickListener(...)` |  |
| 335-335 | package | `SwipeTouchListener touchListener(...)` |  |
| 341-341 | package | `int lastBoundPosition(...)` | Position of the last completed bind. {@link ViewHolder#getBindingAdapterPosition()} |
| 343-357 | package | ` ViewHolder(...)` |  |
| 362-364 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 377-382 | public | `static void runExternalFileAction(...)` | Shared runner for external (out-of-process) file actions, used by the |
| 385-389 | public | `static void runExternalFileAction(...)` |  |
| 392-394 | public | `void onBindViewHolder(...)` |  |
| 403-403 | package | `final int finalPosition(...)` |  |
| 404-404 | package | `final File file(...)` |  |
| 405-405 | package | `final ZipEntryInfo entry(...)` |  |
| 406-406 | package | `final String fileName(...)` |  |
| 407-407 | package | `final Object item(...)` |  |
| 408-408 | package | `final boolean multi(...)` |  |
| 409-409 | package | `final List<FileMenuOrder.MenuItem> visibleMenu(...)` |  |
| 410-410 | package | `final Set<String> disabledIds(...)` |  |
| 411-411 | package | `final Set<String> longPressIds(...)` |  |
| 412-412 | package | `final List<String> targetPaths(...)` |  |
| 413-413 | package | `final boolean finalAllAlreadyHidden(...)` |  |
| 414-414 | package | `final List<File> foldersToPin(...)` |  |
| 415-415 | package | `final boolean removePin(...)` |  |
| 416-416 | package | `final List<File> pluginFiles(...)` |  |
| 417-417 | package | `final List<ExternalActions.Entry> externalFileEntries(...)` |  |
| 418-418 | package | `final List<Uri> externalFileUris(...)` |  |
| 419-419 | package | `final Object finalCompareFile1(...)` |  |
| 420-420 | package | `final Object finalCompareFile2(...)` |  |
| 421-421 | package | `final List<Object> finalDexCompare1(...)` |  |
| 422-422 | package | `final List<Object> finalDexCompare2(...)` |  |
| 423-423 | package | `final ProjectStructureReport finalWebPreviewReport(...)` |  |
| 424-424 | package | `final String decompiledApkBuildType(...)` |  |
| 425-425 | package | `final Set<Integer> selectionPositions(...)` |  |
| 426-426 | package | `final List<Object> targetItems(...)` |  |
| 428-463 | package | ` RowMenuState(...)` |  |
| 472-472 | public | `boolean executeFileMenuAction(...)` |  |
| 477-477 | private | `void showRowMenu(...)` |  |
| 479-479 | package | `boolean mfaMultiSelectMode(...)` |  |
| 480-480 | package | `void mfaMultiSelectMode(...)` |  |
| 481-481 | package | `Integer mfaRangeStartPosition(...)` |  |
| 482-482 | package | `void mfaRangeStartPosition(...)` |  |
| 487-487 | private | `static String extensionOf(...)` |  |
| 498-498 | public | `void handleSwipe(...)` |  |
| 500-500 | public | `void handleMultiSelect(...)` |  |
| 502-502 | private | `List<File> selectedTextFiles(...)` |  |
| 503-503 | package | `List<File> selectedTextFiles(...)` |  |
| 506-506 | public | `List<Object> getSelectedFiles(...)` |  |
| 508-508 | public | `void clearSelection(...)` |  |
| 510-510 | public | `void exitMultiSelectMode(...)` |  |
| 512-512 | public | `void invertSelection(...)` |  |
| 514-514 | public | `void selectSameType(...)` |  |
| 516-516 | public | `void selectAll(...)` |  |
| 519-522 | public | `void onDetachedFromRecyclerView(...)` |  |
