# MainFilesArrayAdapter — 2181L  (sha e7bb75cd54f3)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/MainFilesArrayAdapter.java` · 成员 146 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 107-109 | package | `FolderPinsPort folderPins(...)` |  |
| 113-113 | package | `MainActivity context(...)` |  |
| 114-114 | public | `final Object[] values(...)` |  |
| 115-115 | public | `final boolean isInZip(...)` |  |
| 116-116 | public | `final String currentZipPath(...)` |  |
| 122-122 | public | `final boolean archiveMutable(...)` | True when the browsed archive is a zip-family container whose entries can |
| 123-123 | package | `boolean isSearchResultsMode(...)` |  |
| 124-126 | public | `void setSearchResultsMode(...)` |  |
| 127-129 | public | `boolean isSearchResultsMode(...)` |  |
| 130-131 | public | `final boolean pane1(...)` |  |
| 132-132 | private | `final UIHelper uiHelper(...)` |  |
| 133-133 | private | `final FileIconLoader iconLoader(...)` |  |
| 134-134 | private | `final ApkManifestEditor manifestEditor(...)` |  |
| 135-135 | private | `final ChecksumDialogs checksumDialogs(...)` |  |
| 136-136 | private | `final ArchiveIntegrityDialog archiveIntegrityDialog(...)` |  |
| 137-137 | package | `FilePropertiesDialog propertiesDialog(...)` |  |
| 138-138 | package | `FileOperationsHelper fileOps(...)` |  |
| 139-141 | public | `FileOperationsHelper getFileOperations(...)` |  |
| 142-142 | private | `final ApkToolsHandler apkTools(...)` |  |
| 143-143 | private | `final CommandHelper commandHelper(...)` |  |
| 144-144 | private | `final BatchImageTools batchImages(...)` |  |
| 145-145 | private | `final FileOpener fileOpener(...)` |  |
| 146-148 | public | `FileOpener getFileOpener(...)` |  |
| 149-149 | private | `final EntryDialogs entryDialogs(...)` |  |
| 150-150 | package | `ListPrefsPort listPrefs(...)` |  |
| 153-153 | private | `final FileRowStyle rowStyle(...)` |  |
| 155-155 | private | `final Map<String, Boolean> dirMemo(...)` |  |
| 156-156 | package | `Set<String> pinnedFolders(...)` |  |
| 157-159 | public | `void setMultiSelectMode(...)` |  |
| 160-160 | private | `boolean isMultiSelectMode(...)` |  |
| 161-163 | public | `boolean isMultiSelectMode(...)` |  |
| 164-164 | public | `final Set<Integer> selectedPositions(...)` |  |
| 165-165 | private | `Integer rangeStartPosition(...)` |  |
| 166-174 | public | `void restoreSelection(...)` |  |
| 177-186 | package | `Set<Integer> sanitizeSelectionPositions(...)` |  |
| 190-190 | package | `final Set<Integer> positions(...)` |  |
| 191-191 | package | `final Set<Integer> otherPanePositions(...)` |  |
| 193-196 | package | ` MenuSelectionSnapshot(...)` |  |
| 199-209 | private | `MenuSelectionSnapshot captureMenuSelection(...)` |  |
| 212-212 | private | `final File upFile(...)` |  |
| 213-213 | private | `final File upZipFile(...)` |  |
| 214-214 | private | `final String upZipPath(...)` |  |
| 216-216 | public | `File getUpZipFile(...)` |  |
| 218-254 | public | `boolean isParentDisplayedOnScreen(...)` |  |
| 256-258 | public | `boolean goUp(...)` |  |
| 260-262 | public | `boolean goUpOnBack(...)` |  |
| 265-351 | public | `boolean goUp(...)` |  |
| 354-356 | public | `boolean isUpRow(...)` |  |
| 358-358 | private | `static final int GREEN_NAME(...)` |  |
| 360-371 | public | `int findPositionByName(...)` |  |
| 373-378 | private | `static Object[] getNewValues(...)` |  |
| 380-385 | private | `File[] getOldValues(...)` |  |
| 388-391 | public | `File[] getShownFiles(...)` |  |
| 400-407 | private | `boolean isDir(...)` | Directory test that also works for root-only paths. A plain |
| 414-429 | package | `boolean isSymlink(...)` | Symlink detection for the row badge. Shizuku listings carry the flag |
| 437-454 | private | `boolean resolveDirViaBackend(...)` | Last resort for a path the app cannot stat (RootFile/ShizukuFile carry the |
| 460-514 | private | `void handleRowClick(...)` | Opens a row: navigate when it is a folder, open it otherwise. Restricted |
| 516-519 | package | `public MainFilesArrayAdapter(...)` |  |
| 521-625 | package | `public MainFilesArrayAdapter(...)` |  |
| 627-630 | package | `void feedback(...)` |  |
| 632-634 | package | `void feedback(...)` |  |
| 637-641 | public | `void reloadDisplayPrefs(...)` |  |
| 644-648 | public | `void cancelIconLoader(...)` |  |
| 651-667 | private | `boolean isDirCached(...)` |  |
| 669-671 | public | `void openWithForFile(...)` |  |
| 674-676 | public | `void openWithForFile(...)` |  |
| 679-679 | public | `int getItemCount(...)` |  |
| 681-681 | public | `Object getItem(...)` |  |
| 684-684 | package | `final TextView fileNameView, fileDateView(...)` |  |
| 685-685 | package | `final ImageView fileIconView, appBadgeView, pinView(...)` |  |
| 686-686 | package | `final int defaultNameColor(...)` |  |
| 688-688 | package | `int appliedBackgroundColor(...)` |  |
| 689-689 | package | `View.OnClickListener boundClickListener(...)` |  |
| 690-690 | package | `View.OnLongClickListener boundLongClickListener(...)` |  |
| 691-691 | package | `SwipeTouchListener touchListener(...)` |  |
| 697-697 | package | `int lastBoundPosition(...)` | Position of the last completed bind. {@link ViewHolder#getBindingAdapterPosition()} |
| 699-713 | package | ` ViewHolder(...)` |  |
| 718-741 | public | `ViewHolder onCreateViewHolder(...)` |  |
| 754-810 | public | `static void runExternalFileAction(...)` | Shared runner for external (out-of-process) file actions, used by the |
| 813-817 | public | `static void runExternalFileAction(...)` |  |
| 820-965 | public | `void onBindViewHolder(...)` |  |
| 972-979 | package | `boolean isSafTarget(...)` |  |
| 981-1010 | package | `boolean isTargetOnlyFolder(...)` |  |
| 1013-1013 | package | `final int finalPosition(...)` |  |
| 1014-1014 | package | `final File file(...)` |  |
| 1015-1015 | package | `final ZipEntryInfo entry(...)` |  |
| 1016-1016 | package | `final String fileName(...)` |  |
| 1017-1017 | package | `final Object item(...)` |  |
| 1018-1018 | package | `final boolean multi(...)` |  |
| 1019-1019 | package | `final List<FileMenuOrder.MenuItem> visibleMenu(...)` |  |
| 1020-1020 | package | `final Set<String> disabledIds(...)` |  |
| 1021-1021 | package | `final Set<String> longPressIds(...)` |  |
| 1022-1022 | package | `final List<String> targetPaths(...)` |  |
| 1023-1023 | package | `final boolean finalAllAlreadyHidden(...)` |  |
| 1024-1024 | package | `final List<File> foldersToPin(...)` |  |
| 1025-1025 | package | `final boolean removePin(...)` |  |
| 1026-1026 | package | `final List<File> pluginFiles(...)` |  |
| 1027-1027 | package | `final List<ExternalActions.Entry> externalFileEntries(...)` |  |
| 1028-1028 | package | `final List<Uri> externalFileUris(...)` |  |
| 1029-1029 | package | `final Object finalCompareFile1(...)` |  |
| 1030-1030 | package | `final Object finalCompareFile2(...)` |  |
| 1031-1031 | package | `final List<Object> finalDexCompare1(...)` |  |
| 1032-1032 | package | `final List<Object> finalDexCompare2(...)` |  |
| 1033-1033 | package | `final ProjectStructureReport finalWebPreviewReport(...)` |  |
| 1034-1034 | package | `final String decompiledApkBuildType(...)` |  |
| 1035-1035 | package | `final Set<Integer> selectionPositions(...)` |  |
| 1036-1036 | package | `final List<Object> targetItems(...)` |  |
| 1038-1073 | package | ` RowMenuState(...)` |  |
| 1076-1081 | private | `RowMenuState buildRowMenuState(...)` |  |
| 1083-1643 | package | `void dispatchRowMenuAction(...)` |  |
| 1646-1648 | private | `void showFileTools(...)` |  |
| 1650-1652 | package | `void dispatchToolAction(...)` |  |
| 1654-1656 | package | `void reloadAfterToolChange(...)` |  |
| 1658-1666 | package | `boolean sameParent(...)` |  |
| 1674-1749 | public | `boolean executeFileMenuAction(...)` | Runs a file long-press menu action against the current selection. Used by |
| 1751-1754 | private | `boolean isCurrentPaneAdapter(...)` |  |
| 1757-1767 | private | `Set<String> selectedTargetPaths(...)` |  |
| 1769-1776 | private | `static boolean isVisibleFileMenuAction(...)` |  |
| 1784-1830 | private | `void showRowMenu(...)` | Builds and shows a row's long-press menu on demand. Previously this ran |
| 1832-1833 | private | `void updateFolderCountOnMainScreen(...)` |  |
| 1840-1867 | package | `List<Object> collectDexCompareItems(...)` | Returns the selected files when the selection is exactly one APK or one or |
| 1870-1875 | package | `boolean isAxmlComparable(...)` |  |
| 1877-1879 | private | `static boolean isArchiveExtension(...)` |  |
| 1881-1884 | private | `static String extensionOf(...)` |  |
| 1891-1894 | private | `static boolean needsAxmlStaging(...)` | True for a nested archive entry: it must be extracted to a file before |
| 1896-1909 | private | `File resolveAxmlCompareFile(...)` |  |
| 1911-1929 | package | `boolean isComparableEntry(...)` |  |
| 1931-1944 | private | `File resolveCompareFile(...)` |  |
| 1946-1951 | private | `static boolean allRealFiles(...)` |  |
| 1953-1957 | private | `static List<File> toFileList(...)` |  |
| 1959-1966 | private | `List<File> resolveCompareFileList(...)` |  |
| 1968-1989 | package | `List<Object> singleDexItemList(...)` |  |
| 1994-2002 | package | `boolean isSignableFile(...)` |  |
| 2004-2030 | public | `void handleSwipe(...)` |  |
| 2032-2059 | public | `void handleMultiSelect(...)` |  |
| 2066-2071 | private | `boolean openSelectedTextEditors(...)` | Opens every selected text file in the built-in text editor as its own |
| 2074-2076 | private | `List<File> selectedTextFiles(...)` |  |
| 2078-2089 | package | `List<File> selectedTextFiles(...)` |  |
| 2091-2096 | private | `static boolean isTextLikeName(...)` |  |
| 2098-2107 | public | `List<Object> getSelectedFiles(...)` |  |
| 2109-2115 | public | `void clearSelection(...)` |  |
| 2117-2124 | public | `void exitMultiSelectMode(...)` |  |
| 2126-2134 | public | `void invertSelection(...)` |  |
| 2136-2167 | public | `void selectSameType(...)` |  |
| 2169-2174 | public | `void selectAll(...)` |  |
| 2177-2180 | public | `void onDetachedFromRecyclerView(...)` |  |
