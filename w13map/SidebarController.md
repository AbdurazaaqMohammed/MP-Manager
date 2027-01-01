# SidebarController — 1794L  (sha 3197d2f3c45e)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/SidebarController.java` · 成员 115 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 109-109 | package | `Context hostContext(...)` |  |
| 110-110 | package | `android.os.Handler mainHandler(...)` |  |
| 111-111 | package | `boolean uiAlive(...)` |  |
| 112-112 | package | `int shownPane(...)` |  |
| 113-113 | package | `<T extends View> T hostViewById(...)` |  |
| 114-114 | package | `MaterialAlertDialogBuilder hostDialogBuilder(...)` |  |
| 115-115 | package | `void runFromDrawer(...)` |  |
| 116-116 | package | `void launchExternalSetting(...)` |  |
| 117-117 | package | `void openSafTree(...)` |  |
| 118-118 | package | `void openSidebarDrawer(...)` |  |
| 119-119 | package | `void loadFolderInPane(...)` |  |
| 120-120 | package | `void loadFolderInPaneAsync(...)` |  |
| 121-121 | package | `void loadFolderInPaneAsync(...)` |  |
| 122-122 | package | `void reloadCurrentFolder(...)` |  |
| 123-123 | package | `void highlightAndFocusItem(...)` |  |
| 124-124 | package | `void showSettingsDialog(...)` |  |
| 125-125 | package | `void showFtpServerDialog(...)` |  |
| 126-126 | package | `void openColorPickerTool(...)` |  |
| 127-127 | package | `void openLayoutInspectorTool(...)` |  |
| 128-128 | package | `void refreshMinimizedProcessesUi(...)` |  |
| 129-129 | package | `List<String> bookmarkGroups(...)` |  |
| 130-130 | package | `Map<String, String> bookmarkLabels(...)` |  |
| 131-131 | package | `ArrayList<File> groupBookmarks(...)` |  |
| 132-132 | package | `ArrayList<File> getBookmarks(...)` |  |
| 133-133 | package | `int findBookmarkIndex(...)` |  |
| 134-134 | package | `void showBookmarkMenu(...)` |  |
| 135-135 | package | `void saveBookmarkOrder(...)` |  |
| 136-136 | package | `io.github.abdurazaaqmohammed.ui.files.FtpController getFtp(...)` |  |
| 137-137 | package | `io.github.abdurazaaqmohammed.ui.files.network.NetworkController getNetwork(...)` |  |
| 138-138 | package | `boolean openToolLauncher(...)` |  |
| 139-139 | package | `void pinToolShortcut(...)` |  |
| 140-140 | package | `void showMinimizedProcessesList(...)` |  |
| 141-141 | package | `void showMenuEditTip(...)` |  |
| 142-142 | package | `void showBookmarkShortcut(...)` |  |
| 143-143 | package | `void showArchivePasswords(...)` |  |
| 144-144 | package | `void ensurePluginTrusted(...)` |  |
| 145-145 | package | `void showRecycleBinDialog(...)` |  |
| 146-146 | package | `androidx.appcompat.app.AppCompatActivity hostActivity(...)` |  |
| 150-150 | public | `static final String FAST_ENVIRONMENT_PIN_ID(...)` |  |
| 152-152 | private | `final Host host(...)` |  |
| 153-153 | private | `SidebarAdapter sidebarAdapter(...)` |  |
| 154-154 | private | `RecyclerView sidebarList(...)` |  |
| 155-155 | private | `SwipeRefreshLayout sidebarRefresh(...)` |  |
| 156-156 | private | `ItemTouchHelper sidebarTouchHelper(...)` |  |
| 157-157 | private | `boolean sidebarOrganizeMode(...)` |  |
| 158-158 | private | `SidebarAdapter.EntryType activeDragType(...)` |  |
| 159-159 | private | `String activeDragSection(...)` |  |
| 160-160 | private | `BroadcastReceiver storageRefreshReceiver(...)` |  |
| 161-161 | private | `boolean sidebarDataReady(...)` |  |
| 162-162 | private | `boolean drawerVisible(...)` |  |
| 163-163 | private | `final List<TextView> minimizedMarqueeViews(...)` |  |
| 165-167 | package | `public SidebarController(...)` |  |
| 169-376 | public | `void setupSidebar(...)` |  |
| 378-537 | public | `void updateMinimizedProcessesVisibility(...)` |  |
| 539-549 | public | `void setDrawerVisible(...)` |  |
| 551-599 | private | `void updateSettingsFooterVisibility(...)` |  |
| 601-674 | private | `void attachSidebarTouchHelper(...)` |  |
| 676-692 | private | `void persistSidebarOrderAfterDrag(...)` |  |
| 694-721 | private | `void setSidebarOrganizeMode(...)` |  |
| 723-727 | public | `void exitOrganizeModeIfActive(...)` |  |
| 729-747 | public | `List<String> getSidebarSectionOrder(...)` |  |
| 749-757 | public | `void refreshSidebar(...)` |  |
| 759-780 | public | `void refreshSidebarAsync(...)` |  |
| 782-817 | public | `void ensureSidebarData(...)` |  |
| 819-830 | private | `void bindSidebarData(...)` |  |
| 833-944 | private | `SidebarData loadSidebarData(...)` |  |
| 946-957 | private | `SidebarAdapter.SidebarEntry networkPin(...)` |  |
| 959-970 | private | `File ensureFastEnvironmentDir(...)` |  |
| 972-984 | private | `SidebarAdapter.SidebarEntry fastEnvironmentBookmark(...)` |  |
| 987-999 | package | `Set<String> normalizeHiddenItems(...)` |  |
| 1001-1010 | package | `List<String> filterUserPinnedIds(...)` |  |
| 1013-1013 | package | `List<String> order(...)` |  |
| 1014-1014 | package | `List<String> toolOrder(...)` |  |
| 1015-1015 | package | `Set<String> addedTools(...)` |  |
| 1016-1016 | package | `Set<String> hiddenItems(...)` |  |
| 1017-1017 | package | `boolean showBookmarks(...)` |  |
| 1018-1018 | package | `boolean showGroups(...)` |  |
| 1019-1019 | package | `boolean showPlugins(...)` |  |
| 1020-1020 | package | `boolean hideSectionHeaders(...)` |  |
| 1021-1021 | package | `List<StorageUtil.StorageInfo> storage(...)` |  |
| 1022-1022 | package | `List<File> bookmarks(...)` |  |
| 1023-1023 | package | `Map<String, List<File>> groups(...)` |  |
| 1024-1024 | package | `Map<String, String> labels(...)` |  |
| 1025-1025 | package | `List<SidebarAdapter.SidebarEntry> builtinBookmarks(...)` |  |
| 1026-1026 | package | `List<SidebarAdapter.SidebarEntry> pinned(...)` |  |
| 1029-1046 | private | `void openSidebarEntry(...)` |  |
| 1048-1066 | private | `void showStorageHeaderMenu(...)` |  |
| 1068-1092 | private | `void openStorageInfo(...)` |  |
| 1094-1097 | private | `void launchAddStoragePicker(...)` |  |
| 1099-1113 | private | `Intent buildTreePickerIntent(...)` |  |
| 1115-1150 | private | `void launchTreePicker(...)` |  |
| 1152-1178 | private | `boolean openPinnedEntry(...)` |  |
| 1180-1182 | private | `static SidebarPinsPort sidebarPins(...)` |  |
| 1183-1183 | private | `static io.github.abdurazaaqmohammed.domain.network.common.NetworkProfileStorePort profileStore(...)` |  |
| 1185-1187 | private | `static AppSettingsPrefsPort appSettings(...)` |  |
| 1189-1191 | private | `UiStorePort.Store defaultStore(...)` |  |
| 1193-1203 | private | `void showFastEnvironmentDialog(...)` |  |
| 1206-1243 | public | `boolean executeShortcut(...)` |  |
| 1246-1330 | private | `void showPinMenu(...)` |  |
| 1332-1359 | private | `void showEditPinLabelDialog(...)` |  |
| 1361-1485 | private | `void showPinnedReorderDialog(...)` |  |
| 1487-1489 | private | `void openSidebarTool(...)` |  |
| 1491-1511 | private | `boolean openSidebarToolChecked(...)` |  |
| 1514-1529 | public | `boolean openBuiltInTool(...)` |  |
| 1532-1545 | private | `boolean openPackTool(...)` |  |
| 1548-1558 | private | `boolean openCustomTool(...)` |  |
| 1560-1577 | private | `boolean openExternalSidebar(...)` |  |
| 1579-1585 | private | `void showSidebarBookmarkMenu(...)` |  |
| 1587-1595 | public | `void unregister(...)` |  |
| 1597-1620 | private | `void registerStorageRefreshReceiver(...)` |  |
| 1622-1622 | private | `final SimpleDateFormat recycleDateFormat(...)` |  |
| 1624-1657 | public | `void showRecycleBinDialog(...)` |  |
| 1659-1698 | private | `void showRecycleBinItemActions(...)` |  |
| 1700-1765 | private | `void deleteBinEntriesAsync(...)` |  |
| 1767-1792 | private | `void showRenameBinnedItemDialog(...)` |  |
