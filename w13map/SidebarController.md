# SidebarController — 1671L  (sha ce1458ba9180)

来源: `mp-ui/src/main/java/io/github/abdu/ui/files/SidebarController.java` · 成员 112 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 118-118 | package | `Context hostContext(...)` |  |
| 119-119 | package | `android.os.Handler mainHandler(...)` |  |
| 120-120 | package | `boolean uiAlive(...)` |  |
| 121-121 | package | `int shownPane(...)` |  |
| 122-122 | package | `<T extends View> T hostViewById(...)` |  |
| 123-123 | package | `MaterialAlertDialogBuilder hostDialogBuilder(...)` |  |
| 124-124 | package | `void runFromDrawer(...)` |  |
| 125-125 | package | `void launchExternalSetting(...)` |  |
| 126-126 | package | `void openSafTree(...)` |  |
| 127-127 | package | `void openSidebarDrawer(...)` |  |
| 128-128 | package | `void loadFolderInPane(...)` |  |
| 129-129 | package | `void loadFolderInPaneAsync(...)` |  |
| 130-130 | package | `void loadFolderInPaneAsync(...)` |  |
| 131-131 | package | `void reloadCurrentFolder(...)` |  |
| 132-132 | package | `void highlightAndFocusItem(...)` |  |
| 133-133 | package | `void showSettingsDialog(...)` |  |
| 134-134 | package | `void showFtpServerDialog(...)` |  |
| 135-135 | package | `void openColorPickerTool(...)` |  |
| 136-136 | package | `void openLayoutInspectorTool(...)` |  |
| 137-137 | package | `void refreshMinimizedProcessesUi(...)` |  |
| 138-138 | package | `List<String> bookmarkGroups(...)` |  |
| 139-139 | package | `Map<String, String> bookmarkLabels(...)` |  |
| 140-140 | package | `ArrayList<File> groupBookmarks(...)` |  |
| 141-141 | package | `ArrayList<File> getBookmarks(...)` |  |
| 142-142 | package | `int findBookmarkIndex(...)` |  |
| 143-143 | package | `void showBookmarkMenu(...)` |  |
| 144-144 | package | `void saveBookmarkOrder(...)` |  |
| 145-145 | package | `io.github.abdu.ui.files.FtpController getFtp(...)` |  |
| 146-146 | package | `io.github.abdu.ui.files.network.NetworkController getNetwork(...)` |  |
| 147-147 | package | `boolean openToolLauncher(...)` |  |
| 148-148 | package | `void pinToolShortcut(...)` |  |
| 149-149 | package | `void showMinimizedProcessesList(...)` |  |
| 150-150 | package | `void showMenuEditTip(...)` |  |
| 151-151 | package | `void showBookmarkShortcut(...)` |  |
| 152-152 | package | `void showArchivePasswords(...)` |  |
| 153-153 | package | `void ensurePluginTrusted(...)` |  |
| 154-154 | package | `void showRecycleBinDialog(...)` |  |
| 155-155 | package | `androidx.appcompat.app.AppCompatActivity hostActivity(...)` |  |
| 159-159 | public | `static final String FAST_ENVIRONMENT_PIN_ID(...)` |  |
| 161-161 | private | `final Host host(...)` |  |
| 162-162 | private | `SidebarAdapter sidebarAdapter(...)` |  |
| 163-163 | private | `RecyclerView sidebarList(...)` |  |
| 164-164 | private | `SwipeRefreshLayout sidebarRefresh(...)` |  |
| 165-165 | private | `ItemTouchHelper sidebarTouchHelper(...)` |  |
| 166-166 | private | `boolean sidebarOrganizeMode(...)` |  |
| 167-167 | private | `SidebarAdapter.EntryType activeDragType(...)` |  |
| 168-168 | private | `String activeDragSection(...)` |  |
| 169-169 | private | `BroadcastReceiver storageRefreshReceiver(...)` |  |
| 170-170 | private | `boolean sidebarDataReady(...)` |  |
| 171-171 | private | `boolean drawerVisible(...)` |  |
| 172-172 | private | `final List<TextView> minimizedMarqueeViews(...)` |  |
| 174-176 | package | `public SidebarController(...)` |  |
| 178-385 | public | `void setupSidebar(...)` |  |
| 387-546 | public | `void updateMinimizedProcessesVisibility(...)` |  |
| 548-558 | public | `void setDrawerVisible(...)` |  |
| 560-608 | private | `void updateSettingsFooterVisibility(...)` |  |
| 610-683 | private | `void attachSidebarTouchHelper(...)` |  |
| 685-701 | private | `void persistSidebarOrderAfterDrag(...)` |  |
| 703-730 | private | `void setSidebarOrganizeMode(...)` |  |
| 732-736 | public | `void exitOrganizeModeIfActive(...)` |  |
| 738-756 | public | `List<String> getSidebarSectionOrder(...)` |  |
| 758-766 | public | `void refreshSidebar(...)` |  |
| 768-789 | public | `void refreshSidebarAsync(...)` |  |
| 791-826 | public | `void ensureSidebarData(...)` |  |
| 828-839 | private | `void bindSidebarData(...)` |  |
| 842-953 | private | `SidebarData loadSidebarData(...)` |  |
| 955-966 | private | `SidebarAdapter.SidebarEntry networkPin(...)` |  |
| 968-979 | private | `File ensureFastEnvironmentDir(...)` |  |
| 981-993 | private | `SidebarAdapter.SidebarEntry fastEnvironmentBookmark(...)` |  |
| 996-1008 | package | `Set<String> normalizeHiddenItems(...)` |  |
| 1010-1019 | package | `List<String> filterUserPinnedIds(...)` |  |
| 1022-1022 | package | `List<String> order(...)` |  |
| 1023-1023 | package | `List<String> toolOrder(...)` |  |
| 1024-1024 | package | `Set<String> addedTools(...)` |  |
| 1025-1025 | package | `Set<String> hiddenItems(...)` |  |
| 1026-1026 | package | `boolean showBookmarks(...)` |  |
| 1027-1027 | package | `boolean showGroups(...)` |  |
| 1028-1028 | package | `boolean showPlugins(...)` |  |
| 1029-1029 | package | `boolean hideSectionHeaders(...)` |  |
| 1030-1030 | package | `List<StorageUtil.StorageInfo> storage(...)` |  |
| 1031-1031 | package | `List<File> bookmarks(...)` |  |
| 1032-1032 | package | `Map<String, List<File>> groups(...)` |  |
| 1033-1033 | package | `Map<String, String> labels(...)` |  |
| 1034-1034 | package | `List<SidebarAdapter.SidebarEntry> builtinBookmarks(...)` |  |
| 1035-1035 | package | `List<SidebarAdapter.SidebarEntry> pinned(...)` |  |
| 1038-1055 | private | `void openSidebarEntry(...)` |  |
| 1057-1075 | private | `void showStorageHeaderMenu(...)` |  |
| 1077-1101 | private | `void openStorageInfo(...)` |  |
| 1103-1106 | private | `void launchAddStoragePicker(...)` |  |
| 1108-1122 | private | `Intent buildTreePickerIntent(...)` |  |
| 1124-1159 | private | `void launchTreePicker(...)` |  |
| 1161-1187 | private | `boolean openPinnedEntry(...)` |  |
| 1189-1191 | private | `static SidebarPinsPort sidebarPins(...)` |  |
| 1192-1192 | private | `static io.github.abdu.domain.network.common.NetworkProfileStorePort profileStore(...)` |  |
| 1194-1196 | private | `static AppSettingsPrefsPort appSettings(...)` |  |
| 1198-1200 | private | `UiStorePort.Store defaultStore(...)` |  |
| 1202-1212 | private | `void showFastEnvironmentDialog(...)` |  |
| 1215-1252 | public | `boolean executeShortcut(...)` |  |
| 1255-1339 | private | `void showPinMenu(...)` |  |
| 1341-1368 | private | `void showEditPinLabelDialog(...)` |  |
| 1370-1494 | private | `void showPinnedReorderDialog(...)` |  |
| 1496-1498 | private | `void openSidebarTool(...)` |  |
| 1500-1520 | private | `boolean openSidebarToolChecked(...)` |  |
| 1523-1538 | public | `boolean openBuiltInTool(...)` |  |
| 1541-1554 | private | `boolean openPackTool(...)` |  |
| 1557-1567 | private | `boolean openCustomTool(...)` |  |
| 1569-1586 | private | `boolean openExternalSidebar(...)` |  |
| 1588-1594 | private | `void showSidebarBookmarkMenu(...)` |  |
| 1596-1604 | public | `void unregister(...)` |  |
| 1606-1629 | private | `void registerStorageRefreshReceiver(...)` |  |
| 1631-1631 | private | `final SimpleDateFormat recycleDateFormat(...)` |  |
| 1633-1666 | public | `void showRecycleBinDialog(...)` |  |
