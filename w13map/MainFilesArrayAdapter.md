# MainFilesArrayAdapter — 2759L  (sha 073b583b55d5)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/MainFilesArrayAdapter.java` · 成员 146 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 125-127 | package | `FolderPinsPort folderPins(...)` |  |
| 131-131 | package | `MainActivity context(...)` |  |
| 132-132 | public | `final Object[] values(...)` |  |
| 133-133 | public | `final boolean isInZip(...)` |  |
| 134-134 | public | `final String currentZipPath(...)` |  |
| 140-140 | public | `final boolean archiveMutable(...)` | True when the browsed archive is a zip-family container whose entries can |
| 141-141 | package | `boolean isSearchResultsMode(...)` |  |
| 142-144 | public | `void setSearchResultsMode(...)` |  |
| 145-147 | public | `boolean isSearchResultsMode(...)` |  |
| 148-149 | public | `final boolean pane1(...)` |  |
| 150-150 | private | `final UIHelper uiHelper(...)` |  |
| 151-151 | private | `final FileIconLoader iconLoader(...)` |  |
| 152-152 | private | `final ApkManifestEditor manifestEditor(...)` |  |
| 153-153 | private | `final ChecksumDialogs checksumDialogs(...)` |  |
| 154-154 | private | `final ArchiveIntegrityDialog archiveIntegrityDialog(...)` |  |
| 155-155 | package | `FilePropertiesDialog propertiesDialog(...)` |  |
| 156-156 | package | `FileOperationsHelper fileOps(...)` |  |
| 157-159 | public | `FileOperationsHelper getFileOperations(...)` |  |
| 160-160 | private | `final ApkToolsHandler apkTools(...)` |  |
| 161-161 | private | `final CommandHelper commandHelper(...)` |  |
| 162-162 | private | `final BatchImageTools batchImages(...)` |  |
| 163-163 | private | `final FileOpener fileOpener(...)` |  |
| 164-166 | public | `FileOpener getFileOpener(...)` |  |
| 167-167 | private | `final EntryDialogs entryDialogs(...)` |  |
| 168-168 | package | `ListPrefsPort listPrefs(...)` |  |
| 171-171 | private | `final FileRowStyle rowStyle(...)` |  |
| 173-173 | private | `final Map<String, Boolean> dirMemo(...)` |  |
| 174-174 | package | `Set<String> pinnedFolders(...)` |  |
| 175-177 | public | `void setMultiSelectMode(...)` |  |
| 178-178 | private | `boolean isMultiSelectMode(...)` |  |
| 179-181 | public | `boolean isMultiSelectMode(...)` |  |
| 182-182 | public | `final Set<Integer> selectedPositions(...)` |  |
| 183-183 | private | `Integer rangeStartPosition(...)` |  |
| 184-192 | public | `void restoreSelection(...)` |  |
| 195-204 | package | `Set<Integer> sanitizeSelectionPositions(...)` |  |
| 208-208 | package | `final Set<Integer> positions(...)` |  |
| 209-209 | package | `final Set<Integer> otherPanePositions(...)` |  |
| 211-214 | package | ` MenuSelectionSnapshot(...)` |  |
| 217-227 | private | `MenuSelectionSnapshot captureMenuSelection(...)` |  |
| 230-230 | private | `final File upFile(...)` |  |
| 231-231 | private | `final File upZipFile(...)` |  |
| 232-232 | private | `final String upZipPath(...)` |  |
| 234-234 | public | `File getUpZipFile(...)` |  |
| 236-272 | public | `boolean isParentDisplayedOnScreen(...)` |  |
| 274-276 | public | `boolean goUp(...)` |  |
| 278-280 | public | `boolean goUpOnBack(...)` |  |
| 283-369 | public | `boolean goUp(...)` |  |
| 372-374 | public | `boolean isUpRow(...)` |  |
| 376-376 | private | `static final int GREEN_NAME(...)` |  |
| 378-389 | public | `int findPositionByName(...)` |  |
| 391-396 | private | `static Object[] getNewValues(...)` |  |
| 398-403 | private | `File[] getOldValues(...)` |  |
| 406-409 | public | `File[] getShownFiles(...)` |  |
| 418-425 | private | `boolean isDir(...)` | Directory test that also works for root-only paths. A plain |
| 432-447 | package | `boolean isSymlink(...)` | Symlink detection for the row badge. Shizuku listings carry the flag |
| 455-472 | private | `boolean resolveDirViaBackend(...)` | Last resort for a path the app cannot stat (RootFile/ShizukuFile carry the |
| 478-532 | private | `void handleRowClick(...)` | Opens a row: navigate when it is a folder, open it otherwise. Restricted |
| 534-537 | package | `public MainFilesArrayAdapter(...)` |  |
| 539-643 | package | `public MainFilesArrayAdapter(...)` |  |
| 645-648 | package | `void feedback(...)` |  |
| 650-652 | package | `void feedback(...)` |  |
| 655-659 | public | `void reloadDisplayPrefs(...)` |  |
| 662-666 | public | `void cancelIconLoader(...)` |  |
| 669-685 | private | `boolean isDirCached(...)` |  |
| 687-689 | public | `void openWithForFile(...)` |  |
| 692-694 | public | `void openWithForFile(...)` |  |
| 697-697 | public | `int getItemCount(...)` |  |
| 699-699 | public | `Object getItem(...)` |  |
| 702-702 | package | `final TextView fileNameView, fileDateView(...)` |  |
| 703-703 | package | `final ImageView fileIconView, appBadgeView, pinView(...)` |  |
| 704-704 | package | `final int defaultNameColor(...)` |  |
| 706-706 | package | `int appliedBackgroundColor(...)` |  |
| 707-707 | package | `View.OnClickListener boundClickListener(...)` |  |
| 708-708 | package | `View.OnLongClickListener boundLongClickListener(...)` |  |
| 709-709 | package | `SwipeTouchListener touchListener(...)` |  |
| 715-715 | package | `int lastBoundPosition(...)` | Position of the last completed bind. {@link ViewHolder#getBindingAdapterPosition()} |
| 717-731 | package | ` ViewHolder(...)` |  |
| 736-759 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 772-828 | public | `static void runExternalFileAction(...)` | Shared runner for external (out-of-process) file actions, used by the |
| 831-835 | public | `static void runExternalFileAction(...)` |  |
| 838-983 | public | `void onBindViewHolder(...)` |  |
| 990-997 | package | `boolean isSafTarget(...)` |  |
| 999-1028 | package | `boolean isTargetOnlyFolder(...)` |  |
| 1031-1031 | package | `final int finalPosition(...)` |  |
| 1032-1032 | package | `final File file(...)` |  |
| 1033-1033 | package | `final ZipEntryInfo entry(...)` |  |
| 1034-1034 | package | `final String fileName(...)` |  |
| 1035-1035 | package | `final Object item(...)` |  |
| 1036-1036 | package | `final boolean multi(...)` |  |
| 1037-1037 | package | `final List<FileMenuOrder.MenuItem> visibleMenu(...)` |  |
| 1038-1038 | package | `final Set<String> disabledIds(...)` |  |
| 1039-1039 | package | `final Set<String> longPressIds(...)` |  |
| 1040-1040 | package | `final List<String> targetPaths(...)` |  |
| 1041-1041 | package | `final boolean finalAllAlreadyHidden(...)` |  |
| 1042-1042 | package | `final List<File> foldersToPin(...)` |  |
| 1043-1043 | package | `final boolean removePin(...)` |  |
| 1044-1044 | package | `final List<File> pluginFiles(...)` |  |
| 1045-1045 | package | `final List<ExternalActions.Entry> externalFileEntries(...)` |  |
| 1046-1046 | package | `final List<Uri> externalFileUris(...)` |  |
| 1047-1047 | package | `final Object finalCompareFile1(...)` |  |
| 1048-1048 | package | `final Object finalCompareFile2(...)` |  |
| 1049-1049 | package | `final List<Object> finalDexCompare1(...)` |  |
| 1050-1050 | package | `final List<Object> finalDexCompare2(...)` |  |
| 1051-1051 | package | `final ProjectStructureReport finalWebPreviewReport(...)` |  |
| 1052-1052 | package | `final String decompiledApkBuildType(...)` |  |
| 1053-1053 | package | `final Set<Integer> selectionPositions(...)` |  |
| 1054-1054 | package | `final List<Object> targetItems(...)` |  |
| 1056-1091 | package | ` RowMenuState(...)` |  |
| 1098-1479 | private | `RowMenuState buildRowMenuState(...)` | Builds the long-press row menu model for the adapter. |
| 1481-2041 | package | `void dispatchRowMenuAction(...)` |  |
| 2044-2114 | private | `void showFileTools(...)` |  |
| 2116-2231 | package | `void dispatchToolAction(...)` |  |
| 2233-2235 | package | `void reloadAfterToolChange(...)` |  |
| 2237-2245 | package | `boolean sameParent(...)` |  |
| 2253-2328 | public | `boolean executeFileMenuAction(...)` | Runs a file long-press menu action against the current selection. Used by |
| 2330-2333 | private | `boolean isCurrentPaneAdapter(...)` |  |
| 2336-2346 | private | `Set<String> selectedTargetPaths(...)` |  |
| 2348-2355 | private | `static boolean isVisibleFileMenuAction(...)` |  |
| 2363-2409 | private | `void showRowMenu(...)` | Builds and shows a row's long-press menu on demand. Previously this ran |
| 2411-2412 | private | `void updateFolderCountOnMainScreen(...)` |  |
| 2419-2446 | package | `List<Object> collectDexCompareItems(...)` | Returns the selected files when the selection is exactly one APK or one or |
| 2449-2454 | package | `boolean isAxmlComparable(...)` |  |
| 2456-2458 | private | `static boolean isArchiveExtension(...)` |  |
| 2460-2463 | private | `static String extensionOf(...)` |  |
| 2470-2473 | private | `static boolean needsAxmlStaging(...)` | True for a nested archive entry: it must be extracted to a file before |
| 2475-2488 | private | `File resolveAxmlCompareFile(...)` |  |
| 2490-2508 | package | `boolean isComparableEntry(...)` |  |
| 2510-2523 | private | `File resolveCompareFile(...)` |  |
| 2525-2530 | private | `static boolean allRealFiles(...)` |  |
| 2532-2536 | private | `static List<File> toFileList(...)` |  |
| 2538-2545 | private | `List<File> resolveCompareFileList(...)` |  |
| 2547-2568 | package | `List<Object> singleDexItemList(...)` |  |
| 2573-2581 | package | `boolean isSignableFile(...)` |  |
| 2583-2609 | public | `void handleSwipe(...)` |  |
| 2611-2638 | public | `void handleMultiSelect(...)` |  |
| 2646-2651 | private | `boolean openSelectedTextEditors(...)` | Opens every selected text file in the built-in text editor as its own |
| 2653-2655 | private | `List<File> selectedTextFiles(...)` |  |
| 2656-2667 | package | `List<File> selectedTextFiles(...)` |  |
| 2669-2674 | private | `static boolean isTextLikeName(...)` |  |
| 2676-2685 | public | `List<Object> getSelectedFiles(...)` |  |
| 2687-2693 | public | `void clearSelection(...)` |  |
| 2695-2702 | public | `void exitMultiSelectMode(...)` |  |
| 2704-2712 | public | `void invertSelection(...)` |  |
| 2714-2745 | public | `void selectSameType(...)` |  |
| 2747-2752 | public | `void selectAll(...)` |  |
| 2755-2758 | public | `void onDetachedFromRecyclerView(...)` |  |
