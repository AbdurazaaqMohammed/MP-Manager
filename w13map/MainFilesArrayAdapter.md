# MainFilesArrayAdapter — 2763L  (sha 3b83baba0ebe)

来源: `mp-ui/src/main/java/io/github/abdu/ui/files/MainFilesArrayAdapter.java` · 成员 146 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 129-131 | package | `FolderPinsPort folderPins(...)` |  |
| 135-135 | package | `MainActivity context(...)` |  |
| 136-136 | public | `final Object[] values(...)` |  |
| 137-137 | public | `final boolean isInZip(...)` |  |
| 138-138 | public | `final String currentZipPath(...)` |  |
| 144-144 | public | `final boolean archiveMutable(...)` | True when the browsed archive is a zip-family container whose entries can |
| 145-145 | package | `boolean isSearchResultsMode(...)` |  |
| 146-148 | public | `void setSearchResultsMode(...)` |  |
| 149-151 | public | `boolean isSearchResultsMode(...)` |  |
| 152-153 | public | `final boolean pane1(...)` |  |
| 154-154 | private | `final UIHelper uiHelper(...)` |  |
| 155-155 | private | `final FileIconLoader iconLoader(...)` |  |
| 156-156 | private | `final ApkManifestEditor manifestEditor(...)` |  |
| 157-157 | private | `final ChecksumDialogs checksumDialogs(...)` |  |
| 158-158 | private | `final ArchiveIntegrityDialog archiveIntegrityDialog(...)` |  |
| 159-159 | package | `FilePropertiesDialog propertiesDialog(...)` |  |
| 160-160 | package | `FileOperationsHelper fileOps(...)` |  |
| 161-163 | public | `FileOperationsHelper getFileOperations(...)` |  |
| 164-164 | private | `final ApkToolsHandler apkTools(...)` |  |
| 165-165 | private | `final CommandHelper commandHelper(...)` |  |
| 166-166 | private | `final BatchImageTools batchImages(...)` |  |
| 167-167 | private | `final FileOpener fileOpener(...)` |  |
| 168-170 | public | `FileOpener getFileOpener(...)` |  |
| 171-171 | private | `final EntryDialogs entryDialogs(...)` |  |
| 172-172 | package | `ListPrefsPort listPrefs(...)` |  |
| 175-175 | private | `final FileRowStyle rowStyle(...)` |  |
| 177-177 | private | `final Map<String, Boolean> dirMemo(...)` |  |
| 178-178 | package | `Set<String> pinnedFolders(...)` |  |
| 179-181 | public | `void setMultiSelectMode(...)` |  |
| 182-182 | private | `boolean isMultiSelectMode(...)` |  |
| 183-185 | public | `boolean isMultiSelectMode(...)` |  |
| 186-186 | public | `final Set<Integer> selectedPositions(...)` |  |
| 187-187 | private | `Integer rangeStartPosition(...)` |  |
| 188-196 | public | `void restoreSelection(...)` |  |
| 199-208 | package | `Set<Integer> sanitizeSelectionPositions(...)` |  |
| 212-212 | package | `final Set<Integer> positions(...)` |  |
| 213-213 | package | `final Set<Integer> otherPanePositions(...)` |  |
| 215-218 | package | ` MenuSelectionSnapshot(...)` |  |
| 221-231 | private | `MenuSelectionSnapshot captureMenuSelection(...)` |  |
| 234-234 | private | `final File upFile(...)` |  |
| 235-235 | private | `final File upZipFile(...)` |  |
| 236-236 | private | `final String upZipPath(...)` |  |
| 238-238 | public | `File getUpZipFile(...)` |  |
| 240-276 | public | `boolean isParentDisplayedOnScreen(...)` |  |
| 278-280 | public | `boolean goUp(...)` |  |
| 282-284 | public | `boolean goUpOnBack(...)` |  |
| 287-373 | public | `boolean goUp(...)` |  |
| 376-378 | public | `boolean isUpRow(...)` |  |
| 380-380 | private | `static final int GREEN_NAME(...)` |  |
| 382-393 | public | `int findPositionByName(...)` |  |
| 395-400 | private | `static Object[] getNewValues(...)` |  |
| 402-407 | private | `File[] getOldValues(...)` |  |
| 410-413 | public | `File[] getShownFiles(...)` |  |
| 422-429 | private | `boolean isDir(...)` | Directory test that also works for root-only paths. A plain |
| 436-451 | package | `boolean isSymlink(...)` | Symlink detection for the row badge. Shizuku listings carry the flag |
| 459-476 | private | `boolean resolveDirViaBackend(...)` | Last resort for a path the app cannot stat (RootFile/ShizukuFile carry the |
| 482-536 | private | `void handleRowClick(...)` | Opens a row: navigate when it is a folder, open it otherwise. Restricted |
| 538-541 | package | `public MainFilesArrayAdapter(...)` |  |
| 543-647 | package | `public MainFilesArrayAdapter(...)` |  |
| 649-652 | package | `void feedback(...)` |  |
| 654-656 | package | `void feedback(...)` |  |
| 659-663 | public | `void reloadDisplayPrefs(...)` |  |
| 666-670 | public | `void cancelIconLoader(...)` |  |
| 673-689 | private | `boolean isDirCached(...)` |  |
| 691-693 | public | `void openWithForFile(...)` |  |
| 696-698 | public | `void openWithForFile(...)` |  |
| 701-701 | public | `int getItemCount(...)` |  |
| 703-703 | public | `Object getItem(...)` |  |
| 706-706 | package | `final TextView fileNameView, fileDateView(...)` |  |
| 707-707 | package | `final ImageView fileIconView, appBadgeView, pinView(...)` |  |
| 708-708 | package | `final int defaultNameColor(...)` |  |
| 710-710 | package | `int appliedBackgroundColor(...)` |  |
| 711-711 | package | `View.OnClickListener boundClickListener(...)` |  |
| 712-712 | package | `View.OnLongClickListener boundLongClickListener(...)` |  |
| 713-713 | package | `SwipeTouchListener touchListener(...)` |  |
| 719-719 | package | `int lastBoundPosition(...)` | Position of the last completed bind. {@link ViewHolder#getBindingAdapterPosition()} |
| 721-735 | package | ` ViewHolder(...)` |  |
| 740-763 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 776-832 | public | `static void runExternalFileAction(...)` | Shared runner for external (out-of-process) file actions, used by the |
| 835-839 | public | `static void runExternalFileAction(...)` |  |
| 842-987 | public | `void onBindViewHolder(...)` |  |
| 994-1001 | package | `boolean isSafTarget(...)` |  |
| 1003-1032 | package | `boolean isTargetOnlyFolder(...)` |  |
| 1035-1035 | package | `final int finalPosition(...)` |  |
| 1036-1036 | package | `final File file(...)` |  |
| 1037-1037 | package | `final ZipEntryInfo entry(...)` |  |
| 1038-1038 | package | `final String fileName(...)` |  |
| 1039-1039 | package | `final Object item(...)` |  |
| 1040-1040 | package | `final boolean multi(...)` |  |
| 1041-1041 | package | `final List<FileMenuOrder.MenuItem> visibleMenu(...)` |  |
| 1042-1042 | package | `final Set<String> disabledIds(...)` |  |
| 1043-1043 | package | `final Set<String> longPressIds(...)` |  |
| 1044-1044 | package | `final List<String> targetPaths(...)` |  |
| 1045-1045 | package | `final boolean finalAllAlreadyHidden(...)` |  |
| 1046-1046 | package | `final List<File> foldersToPin(...)` |  |
| 1047-1047 | package | `final boolean removePin(...)` |  |
| 1048-1048 | package | `final List<File> pluginFiles(...)` |  |
| 1049-1049 | package | `final List<ExternalActions.Entry> externalFileEntries(...)` |  |
| 1050-1050 | package | `final List<Uri> externalFileUris(...)` |  |
| 1051-1051 | package | `final Object finalCompareFile1(...)` |  |
| 1052-1052 | package | `final Object finalCompareFile2(...)` |  |
| 1053-1053 | package | `final List<Object> finalDexCompare1(...)` |  |
| 1054-1054 | package | `final List<Object> finalDexCompare2(...)` |  |
| 1055-1055 | package | `final ProjectStructureReport finalWebPreviewReport(...)` |  |
| 1056-1056 | package | `final String decompiledApkBuildType(...)` |  |
| 1057-1057 | package | `final Set<Integer> selectionPositions(...)` |  |
| 1058-1058 | package | `final List<Object> targetItems(...)` |  |
| 1060-1095 | package | ` RowMenuState(...)` |  |
| 1102-1483 | private | `RowMenuState buildRowMenuState(...)` | Builds the long-press row menu model for the adapter. |
| 1485-2045 | package | `void dispatchRowMenuAction(...)` |  |
| 2048-2118 | private | `void showFileTools(...)` |  |
| 2120-2235 | package | `void dispatchToolAction(...)` |  |
| 2237-2239 | package | `void reloadAfterToolChange(...)` |  |
| 2241-2249 | package | `boolean sameParent(...)` |  |
| 2257-2332 | public | `boolean executeFileMenuAction(...)` | Runs a file long-press menu action against the current selection. Used by |
| 2334-2337 | private | `boolean isCurrentPaneAdapter(...)` |  |
| 2340-2350 | private | `Set<String> selectedTargetPaths(...)` |  |
| 2352-2359 | private | `static boolean isVisibleFileMenuAction(...)` |  |
| 2367-2413 | private | `void showRowMenu(...)` | Builds and shows a row's long-press menu on demand. Previously this ran |
| 2415-2416 | private | `void updateFolderCountOnMainScreen(...)` |  |
| 2423-2450 | package | `List<Object> collectDexCompareItems(...)` | Returns the selected files when the selection is exactly one APK or one or |
| 2453-2458 | package | `boolean isAxmlComparable(...)` |  |
| 2460-2462 | private | `static boolean isArchiveExtension(...)` |  |
| 2464-2467 | private | `static String extensionOf(...)` |  |
| 2474-2477 | private | `static boolean needsAxmlStaging(...)` | True for a nested archive entry: it must be extracted to a file before |
| 2479-2492 | private | `File resolveAxmlCompareFile(...)` |  |
| 2494-2512 | package | `boolean isComparableEntry(...)` |  |
| 2514-2527 | private | `File resolveCompareFile(...)` |  |
| 2529-2534 | private | `static boolean allRealFiles(...)` |  |
| 2536-2540 | private | `static List<File> toFileList(...)` |  |
| 2542-2549 | private | `List<File> resolveCompareFileList(...)` |  |
| 2551-2572 | package | `List<Object> singleDexItemList(...)` |  |
| 2577-2585 | package | `boolean isSignableFile(...)` |  |
| 2587-2613 | public | `void handleSwipe(...)` |  |
| 2615-2642 | public | `void handleMultiSelect(...)` |  |
| 2650-2655 | private | `boolean openSelectedTextEditors(...)` | Opens every selected text file in the built-in text editor as its own |
| 2657-2659 | private | `List<File> selectedTextFiles(...)` |  |
| 2660-2671 | package | `List<File> selectedTextFiles(...)` |  |
| 2673-2678 | private | `static boolean isTextLikeName(...)` |  |
| 2680-2689 | public | `List<Object> getSelectedFiles(...)` |  |
| 2691-2697 | public | `void clearSelection(...)` |  |
| 2699-2706 | public | `void exitMultiSelectMode(...)` |  |
| 2708-2716 | public | `void invertSelection(...)` |  |
| 2718-2749 | public | `void selectSameType(...)` |  |
| 2751-2756 | public | `void selectAll(...)` |  |
| 2759-2762 | public | `void onDetachedFromRecyclerView(...)` |  |
